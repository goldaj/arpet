package fr.arpet.app.lite;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/** One authenticated stream per foreground run. The GL thread can only
 * submit when idle. It never waits for the server, including on teardown. */
final class PoseLink implements Closeable {
    private final String address,certificate;
    private SSLSocketFactory factory;
    private X509Certificate expected;
    private InetAddress endpoint;
    private SSLSocket channel;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"ARPet-pose");t.setDaemon(true);return t;
    });
    private final AtomicReference<Socket> socket=new AtomicReference<>();
    private final AtomicReference<PoseWindow.Reply> latest=new AtomicReference<>();
    private volatile long retryAfter;
    private volatile boolean closed,busy;
    private volatile int failures;
    private volatile String issue="";
    private volatile long received;
    private long offered,lastUsed;
    PoseLink(String address,String certificate){this.address=address;this.certificate=certificate;}
    int failures(){return failures;}
    String issue(){return issue;}
    long offered(){return offered;}
    long received(){return received;}
    PoseWindow.Reply poll(){return latest.getAndSet(null);}
    synchronized boolean offer(PoseWindow.Query q){
        if(closed||busy||q==null||retryAfter!=0&&System.nanoTime()<retryAfter)return false;
        offered++;busy=true;
        worker.execute(()->{
            try{
                var result=exchange(q);
                if(!closed){
                    failures=0;retryAfter=0;issue="";received++;
                    latest.set(result);
                }
            }catch(Exception e){
                disconnect();channel=null;
                issue=e.getClass().getSimpleName();
                retryAfter=System.nanoTime()+Math.min(16,1<<Math.min(4,failures))*1_000_000_000L;
                failures++;
            }finally{busy=false;}
        });
        return true;
    }
    private void configure()throws Exception{
        if(!address.matches("100[.][0-9]{2,3}[.][0-9]{1,3}[.][0-9]{1,3}"))throw new IOException();
        String[] parts=address.split("[.]");
        byte[] raw=new byte[4];
        for(int i=0;i<4;i++){
            int n=Integer.parseInt(parts[i]);
            if(n>255||i==1&&(n<64||n>127))throw new IOException();
            raw[i]=(byte)n;
        }
        endpoint=InetAddress.getByAddress(raw);
        expected=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(
            new ByteArrayInputStream(Base64.getDecoder().decode(certificate)));
        expected.checkValidity();
        KeyStore store=KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null,null);
        store.setCertificateEntry("arpet",expected);
        var tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(store);
        var context=SSLContext.getInstance("TLS");
        context.init(null,tm.getTrustManagers(),null);
        factory=context.getSocketFactory();
    }
    private void connect()throws Exception{
        if(factory==null)configure();
        var tcp=new Socket();
        socket.set(tcp);
        if(closed)throw new IOException();
        tcp.setTcpNoDelay(true);tcp.setSoTimeout(1800);
        tcp.connect(new InetSocketAddress(endpoint,17443),1200);
        var secure=(SSLSocket)factory.createSocket(tcp,address,17443,true);
        var parameters=secure.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        secure.setSSLParameters(parameters);
        secure.startHandshake();
        if(!expected.equals(secure.getSession().getPeerCertificates()[0]))throw new IOException();
        secure.setSoTimeout(750);
        channel=secure;
    }
    private PoseWindow.Reply exchange(PoseWindow.Query q)throws Exception{
        long start=System.nanoTime();
        // Server idles out after 5 s. A long pause in observations may
        // otherwise make the first fix after recovery fail on a stale stream.
        if(channel!=null&&start-lastUsed>4_000_000_000L){disconnect();channel=null;}
        if(channel==null)connect();
        if(closed)throw new IOException();
        var out=channel.getOutputStream();
        out.write(q.packet());out.flush();
        byte[] bytes=new byte[PoseWindow.REPLY_SIZE];
        new DataInputStream(channel.getInputStream()).readFully(bytes);
        var result=PoseWindow.parse(q,bytes,System.nanoTime()-start);
        if(result==null)throw new IOException();
        lastUsed=System.nanoTime();
        return result;
    }
    private void disconnect(){
        var s=socket.getAndSet(null);
        if(s!=null)try{s.close();}catch(IOException ignored){}
    }
    @Override public synchronized void close(){
        if(closed)return;
        closed=true;latest.set(null);
        // Only the underlying TCP socket needs closing, never a TLS handshake
        // or a close_notify on the UI thread. Pending calls cannot be reused.
        disconnect();
        worker.shutdownNow();
    }
}
