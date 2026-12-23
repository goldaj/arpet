package fr.arpet.app.lite;

/** L'ordre définit le menu. Les identifiants historiques du journal n'en dépendent pas. */
enum TraceMode {
    ALL(1,"Tout",true,true,true),
    EDGES(0,"Contours",true,false,false),
    CALCULATIONS(2,"Calculs",false,true,false),
    MAP(3,"Carte",false,false,true);

    final int code;
    final String label;
    final boolean edges,calculations,map;

    TraceMode(int code,String label,boolean edges,boolean calculations,boolean map){
        this.code=code;this.label=label;
        this.edges=edges;this.calculations=calculations;this.map=map;
    }

    boolean obstacles(){return calculations||map;}

    String legend(){
        StringBuilder text=new StringBuilder();
        if(edges)text.append("<font color='#4DFFF0'>— 2D</font> · ● coins · <font color='#FF83E8'>● joints</font> · ┄ 3D "+
            "<font color='#96FF56'>verticale</font> / <font color='#FFAB57'>horizontale</font> / "+
            "<font color='#E0B0FF'>oblique</font>");
        if(calculations){
            if(text.length()>0)text.append("<br>");
            text.append("● points · <font color='#74DDFF'>+ grille 25 cm</font> · "+
                "<font color='#52FBA0'>● suivi</font> · <font color='#FF8580'>× rejet</font> · "+
                "<font color='#D3AEFF'>— flux</font> · <font color='#FFCE52'>○ appui</font> · <font color='#FFE987'>▭ A4</font> · <font color='#FF9E64'>– parallaxe</font> · <font color='#B8FFB6'>– direction</font>");
            if(!map)text.append(" · <font color='#FF8CDC'>obstacles</font>");
        }
        if(map){
            if(text.length()>0)text.append("<br>");
            text.append("<font color='#72EADC'>▲ caméra</font> · <font color='#FFCF5A'>● compagnon</font> · "+
                "<font color='#FF84C7'>● obstacle · ○ à vérifier</font> · 1 m par cercle · toucher pour changer de côté");
        }
        if(map)text.append(" · <font color='#F9F081'>occultation</font> · <font color='#DBACFF'>plateau</font> · "+
            "<font color='#61F3AC'>abri</font> · <font color='#B4EBD1'>┄ rayon libre</font>");
        return text.toString();
    }

    // Le cadran et l'indicateur hors champ partagent la zone entre les deux
    // panneaux, y compris quand Mesures ou Réglages est ouvert.
    record Dial(int top,int size){}
    static Dial dial(int top,int bottom,int preferred,int margin){
        int size=Math.min(preferred,Math.max(0,bottom-top-2*margin));
        return new Dial(Math.max(top,bottom-margin-size),size);
    }
}
