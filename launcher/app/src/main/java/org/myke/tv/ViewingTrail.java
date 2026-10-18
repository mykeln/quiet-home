package org.myke.tv;
import java.util.*;
/** Browser-like viewing history: going back does not discard the forward path. */
final class ViewingTrail {
    final List<String> items;
    int position;
    ViewingTrail(List<String> items,int position){this.items=new ArrayList<>(items);this.position=Math.max(-1,Math.min(position,items.size()-1));}
    int previous(){return position>0?position-1:-1;}
    int next(){return position+1<items.size()?position+1:-1;}
    String current(){return position>=0?items.get(position):"";}
    void move(int index){if(index<0||index>=items.size())throw new IllegalArgumentException();position=index;}
    void append(String id){
        while(items.size()>position+1)items.remove(items.size()-1);
        items.add(id);position=items.size()-1;
        if(items.size()>2048){items.remove(0);position--;}
    }
}
