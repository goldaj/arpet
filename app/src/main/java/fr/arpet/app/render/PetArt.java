package fr.arpet.app.render;

/**
 * Geometry, transforms and GLSL shared with the desktop inspection sheet.
 * Local units are radii. The body and its shadow share one ground point.
 */
final class PetArt {
    private PetArt() {}

    record Body(float sx, float sy, float sz, float bottom) {
        // The pad compresses the lowest tufts and releases them on take-off.
        float sole(float elevation) {
            float t = Math.max(0, Math.min(1, elevation / .065f));
            return bottom + .066f * (1 - t*t*(3 - 2*t));
        }

        float centre(float verticalRadius, float elevation) {
            return elevation - verticalRadius * sy * sole(elevation);
        }
    }

    static Body body(float[] vertices) {
        float minX=1, minY=1, minZ=1, maxX=-1, maxY=-1, maxZ=-1;
        for (int i=0; i<vertices.length; i+=FurGeometry.FLOATS_PER_VERTEX) {
            minX = Math.min(minX, vertices[i]);
            minY = Math.min(minY, vertices[i+1]);
            minZ = Math.min(minZ, vertices[i+2]);
            maxX = Math.max(maxX, vertices[i]);
            maxY = Math.max(maxY, vertices[i+1]);
            maxZ = Math.max(maxZ, vertices[i+2]);
        }
        // Calibrate each level once. The neutral fur spans one diameter on each axis.
        Body raw = new Body(1,1,1,minY);
        return new Body(2/(maxX-minX), 2/(maxY-raw.sole(0)), 2/(maxZ-minZ), minY);
    }

    static final float EYE_X=.276f, EYE_Y=.116f, EYE_Z=.760f;
    static final float EYE_WIDTH=.245f, EYE_HEIGHT=.274f, EYE_DEPTH=.162f;
    static final float EYE_YAW=18, EYE_PITCH=-8;

    /** One intact globe per eye. Iris, pupil, lids and glints live on that surface. */
    static float[] globe() {
        int lat=16, lon=24;
        float[] a=new float[lat*lon*6*FurGeometry.FLOATS_PER_VERTEX];
        int k=0;
        for(int i=0;i<lat;i++)for(int j=0;j<lon;j++){
            float[] n1=direction(i*Math.PI/lat,j*2*Math.PI/lon),n2=direction((i+1)*Math.PI/lat,j*2*Math.PI/lon);
            float[] n3=direction(i*Math.PI/lat,(j+1)*2*Math.PI/lon),n4=direction((i+1)*Math.PI/lat,(j+1)*2*Math.PI/lon);
            for(float[] n:new float[][]{n1,n2,n3,n3,n2,n4}){
                for(float x:n)a[k++]=x;
                for(float x:n)a[k++]=x;
                a[k++]=1;
            }
        }
        return a;
    }

    private static float[] direction(double theta,double phi){
        return new float[]{(float)(Math.sin(theta)*Math.sin(phi)),(float)Math.cos(theta),
            (float)(Math.sin(theta)*Math.cos(phi))};
    }

    static float exposure(float previous, float sample, double dt) {
        if (!Float.isFinite(sample)) return previous;
        float target=Math.max(.65f,Math.min(1.45f,sample));
        return previous + (target-previous)*(float)(1-Math.exp(-Math.max(0,dt)/.28));
    }

    static final String VERTEX = """
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute float aShade;
        uniform mat4 uModel, uMvp, uNormal;
        uniform vec3 uCamera;
        uniform float uSole;
        varying vec3 vNormal, vLocal, vView;
        varying float vShade;
        void main(){
            vec3 p=aPos;
            p.y=max(p.y,uSole);
            vLocal=aPos;
            vNormal=normalize(mat3(uNormal)*aNormal);
            vView=uCamera-(uModel*vec4(p,1.)).xyz;
            vShade=aShade;
            gl_Position=uMvp*vec4(p,1.);
        }
        """;

    static final String FRAGMENT = """
        precision mediump float;
        varying vec3 vNormal, vLocal, vView;
        varying float vShade;
        uniform float uLight, uSide, uOpen;
        uniform vec2 uGaze;
        vec3 fur(vec3 n,vec3 key,vec3 v){
            float wrap=.5+.5*dot(n,key);
            float rim=1.-clamp(dot(n,v),0.,1.);
            float swirl=sin(9.*vLocal.y+5.*vLocal.z);
            float grain=sin(100.*vLocal.x+54.*vLocal.z+6.*swirl)
                       *sin(46.*vLocal.z-37.*vLocal.y+2.*swirl);
            float variation=(.99+.12*grain)*vShade;
            vec3 coat=vec3(.152,.153,.164)*(.34+.99*wrap)*variation;
            vec3 lightEdge=vec3(.068,.081,.099)*rim*rim*(.4+.6*wrap);
            return (coat+lightEdge)*(.85+.15*n.y)*uLight;
        }
        vec3 eye(vec3 n,vec3 key,vec3 v){
            vec2 uv=vLocal.xy;
            float radius=length(uv);
            float lift=.32*smoothstep(.24,.69,uGaze.y);
            vec2 irisUv=uv-vec2(uGaze.x-uSide*.14,.015+lift);
            float iris=length(irisUv);
            float diffuse=max(0.,dot(n,key));
            vec3 cream=vec3(.99,.922,.795)*(.72+.31*diffuse)
                     * (1.-.26*smoothstep(.57,.98,radius));
            vec3 brown=mix(vec3(.093,.048,.027),vec3(.52,.275,.125),
                           smoothstep(.10,.52,iris)*(.68-.60*irisUv.y));
            brown*=1.-.57*smoothstep(.45,.52,iris);
            vec3 pupil=vec3(.026,.019,.023);
            vec3 globe=mix(mix(pupil,brown,smoothstep(.317,.337,iris)),
                           cream,smoothstep(.504,.531,iris));
            // Broad corneal reflection and two soft highlights, all view dependent.
            vec3 h=normalize(key+.85*v);
            float spec=max(dot(n,h),0.);
            float sheen=pow(spec,22.);
            vec2 centre=vec2(-.155,.173)+.115*v.xy;
            float glint=1.-smoothstep(.069,.103,length(irisUv-centre));
            float glint2=1.-smoothstep(.024,.043,length(irisUv-centre-vec2(.195,.072)));
            globe=globe*mix(1.,uLight,.46)+vec3(.14,.15,.18)*sheen
                   +vec3(.97,.98,1.)*(glint+.72*glint2)*smoothstep(.04,.40,dot(n,v));

            // Curved upper and lower lids slide over a stationary globe.
            float seam=.18*uv.x*uv.x-.075;
            float opening=uOpen*sqrt(max(0.,1.-uv.x*uv.x));
            float lower=seam-opening*.97;
            float upper=seam+opening*1.12;
            float edge=min(uv.y-lower,upper-uv.y);
            float mask=smoothstep(-.024,.024,edge)*smoothstep(0.,.08,uOpen)
                     *smoothstep(.00,.14,vLocal.z);
            vec3 lid=vec3(.113,.113,.124)*(.69+.52*diffuse)*uLight;
            float crease=1.-smoothstep(.018,.056,abs(edge));
            lid*=1.-.77*crease;
            return mix(lid,globe*(.69+.31*smoothstep(0.,.17,edge)),mask);
        }
        void main(){
            vec3 n=normalize(vNormal);
            vec3 v=normalize(vView);
            vec3 key=normalize(vec3(-.48,.76,.62));
            if(uSide==0.) gl_FragColor=vec4(fur(n,key,v),1.);
            else gl_FragColor=vec4(eye(n,key,v),1.);
        }
        """;

    static final String SHADOW_VERTEX = """
        attribute vec3 aPos;
        uniform mat4 uMvp;
        varying vec2 v;
        void main(){
            v=aPos.xz;
            gl_Position=uMvp*vec4(aPos,1.);
        }
        """;

    static final String SHADOW_FRAGMENT = """
        precision mediump float;
        varying vec2 v;
        uniform float uHeight;
        void main(){
            float d=length(v);
            float air=smoothstep(0.,.16,uHeight);
            // From above, perspective hides the centre of the ground patch under
            // the coat. Keep a soft fringe beyond its footprint, then release
            // the dark contact area as the companion leaves the floor.
            float core=.54*(1.-smoothstep(.06,.46,d))*exp(-uHeight*40.);
            float penumbra=(.40-.24*air)*(1.-smoothstep(.21-.19*air,1.,d));
            gl_FragColor=vec4(0.,0.,0.,core+penumbra*(1.-core));
        }
        """;
}
