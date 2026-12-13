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

    static final float EYE_X=.276f, EYE_Y=.255f, EYE_Z=.724f;
    static final float EYE_WIDTH=.250f, EYE_HEIGHT=.271f, EYE_DEPTH=.162f;
    static final float EYE_YAW=19, EYE_PITCH=-18;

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
        uniform vec2 uSway;
        varying vec3 vNormal, vLocal, vView;
        varying float vShade;
        void main(){
            vec3 p=aPos;
            // Only the soft ends move. Keep the roots, eyelids and pad fixed.
            if(uSole>-.999){
                float tip=smoothstep(.842,.98,dot(p,p))*smoothstep(-.78,-.44,p.y);
                p.xz+=uSway*tip*vec2(.45+p.y,.5-.4*p.x);
            }
            p.y=max(p.y,uSole);
            vLocal=aPos;
            vNormal=normalize(mat3(uNormal)*aNormal);
            vView=uCamera-(uModel*vec4(p,1.)).xyz;
            vShade=aShade;
            gl_Position=uMvp*vec4(p,1.);
        }
        """;

    // Both geometry and contact shadows use the *linear optical* depth of
    // each fragment. Invalid samples contribute zero to both channels.
    private static final String OCCLUSION = """
        precision mediump float;
        uniform sampler2D uScene;
        uniform vec2 uPixel;
        bool behindScene(){
            if(uPixel.x==0.)return false;
            vec4 mask=texture2D(uScene,gl_FragCoord.xy*uPixel);
            return mask.a>.53 && (mask.r*6.375)*gl_FragCoord.w<.995*mask.a;
        }
        """;
    static final String FRAGMENT = OCCLUSION + """
        varying vec3 vNormal, vLocal, vView;
        varying float vShade;
        uniform float uLight, uSide, uOpen;
        uniform vec2 uGaze;
        uniform vec3 uTint,uKey;
        vec3 fur(vec3 n,vec3 key,vec3 v){
            float wrap=.5+.5*dot(n,key);
            float rim=1.-clamp(dot(n,v),0.,1.);
            float swirl=sin(9.*vLocal.y+5.*vLocal.z);
            float grain=sin(132.*vLocal.x+54.*vLocal.z+8.*swirl)
                       *sin(55.*vLocal.z-39.*vLocal.y+2.*swirl);
            float tips=smoothstep(.82,.98,dot(vLocal,vLocal));
            float variation=(1.+.135*grain)*vShade;
            float upright=smoothstep(-.9,.45,n.y);
            vec3 coat=vec3(.144,.146,.166)*(.36+.89*wrap)*variation;
            vec3 lightEdge=vec3(.11,.128,.145)*rim*rim*(.20+.80*wrap)*(.74+.26*vShade);
            float glimmer=(.26+.74*tips)*wrap*wrap;
            vec3 glints=vec3(.047,.046,.054)*glimmer*(.38+.62*vShade);
            return (coat+lightEdge+glints)*(.64+.36*upright)*uLight;
        }
        vec3 eye(vec3 n,vec3 key,vec3 v){
            vec2 uv=vLocal.xy;
            float radius=length(uv);
            float lift=.255*smoothstep(.10,.74,uGaze.y)-.068*smoothstep(.0,.18,-uGaze.y);
            vec2 irisUv=uv-vec2(uGaze.x-uSide*.104,.018+lift);
            float iris=length(irisUv);
            float diffuse=max(0.,dot(n,key));
            vec3 cream=vec3(1.,.945,.84)*(.77+.27*diffuse)
                     * (1.-.26*smoothstep(.68,.98,radius));
            vec3 brown=mix(vec3(.093,.048,.027),vec3(.52,.275,.125),
                           smoothstep(.10,.52,iris)*(.68-.60*irisUv.y));
            // Warm radial striations and the dark edge of the iris.
            vec2 radial=irisUv/max(.05,iris);
            float strands=sin(radial.x*46.+radial.y*24.+iris*1.35)
                         *sin(radial.y*49.-radial.x*12.);
            brown*=1.08+.19*strands;
            brown+=vec3(.13,.08,.033)*smoothstep(.12,.6,-irisUv.y);
            brown*=1.-.70*smoothstep(.5,.606,iris);
            vec3 pupil=vec3(.026,.019,.023);
            vec3 globe=mix(mix(pupil,brown,smoothstep(.385,.406,iris)),
                           cream,smoothstep(.581,.61,iris));
            // Broad corneal reflection and two soft highlights, all view dependent.
            vec3 h=normalize(key+.85*v);
            float spec=max(dot(n,h),0.);
            float sheen=pow(spec,22.);
            vec2 centre=vec2(-.135,.19)+.084*v.xy+.092*key.xy;
            float glint=1.-smoothstep(.077,.115,length(irisUv-centre));
            float glint2=1.-smoothstep(.029,.053,length(irisUv-centre-vec2(.218,.063)));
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
            if(behindScene())discard;
            vec3 n=normalize(vNormal);
            vec3 v=normalize(vView);
            vec3 key=normalize(uKey);
            if(uSide==0.) gl_FragColor=vec4(fur(n,key,v)*uTint,1.);
            else gl_FragColor=vec4(eye(n,key,v)*mix(vec3(1.),uTint,.66),1.);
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

    static final String SHADOW_FRAGMENT = OCCLUSION + """
        varying vec2 v;
        uniform float uHeight;
        uniform vec2 uDirection,uContact;
        void main(){
            if(behindScene())discard;
            float d=length(v);
            float air=smoothstep(0.,.16,uHeight);
            // Tight contact releases quickly. The larger cast shadow stays
            // visible in midair, offset away from the estimated key light.
            float direct=uContact.y;
            float pressure=exp(-uHeight*53.);
            float core=.84*(1.-smoothstep(.045,.42,d))*pressure;
            float fringe=(.43+.08*pressure)*(1.-smoothstep(.22,.78,d))*(1.-air*.91);
            vec2 key=uDirection/max(.25,length(uDirection));
            vec2 footprint=v+uDirection*(.15+.12*direct+.13*air);
            float along=dot(footprint,key);
            float r=sqrt(max(0.,dot(footprint,footprint)-.22*direct*along*along));
            float penumbra=(.25+.23*direct)*(1.-.49*air)
                *(1.-smoothstep(.21+.18*direct-.09*air,.88+.09*air,r));
            float opacity=1.-(1.-core)*(1.-fringe)*(1.-penumbra);
            float floorGain=.70+.38*uContact.x;
            gl_FragColor=vec4(.014,.019,.027,opacity*floorGain*(1.-smoothstep(.83,1.,d)));
        }
        """;
}
