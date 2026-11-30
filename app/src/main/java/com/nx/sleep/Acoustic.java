package com.nx.sleep;
public final class Acoustic {
 private double floor=-65; private int run=0; private long frames=0, events=0, loud=0; private boolean inEvent=false;
 public void add(double db){frames++; if(db<floor)floor=.95*floor+.05*db; else floor=.999*floor+.001*db;
 boolean above=db>Math.max(-48,floor+12); if(above){loud++;run++;if(run>=3&&!inEvent){events++;inEvent=true;}}else{run=0;inEvent=false;}}
 public long events(){return events;} public double activeSeconds(){return loud/10.0;} public double duration(){return frames/10.0;}
}