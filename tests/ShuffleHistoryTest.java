package org.myke.tv;
import java.util.*;
public class ShuffleHistoryTest {
 public static void main(String[] args){
  List<String> ids=new ArrayList<>();for(int i=0;i<2000;i++)ids.add("art-"+i);
  ShuffleHistory h=new ShuffleHistory(Collections.emptySet());Random random=new Random(7);String current="";
  Set<String> cycle=new HashSet<>();
  for(int i=0;i<4000;i++){
   int index=h.choose(ids,current,Collections.emptySet(),random);String next=ids.get(index);
   if(next.equals(current)||!cycle.add(next))throw new AssertionError("Repeated before exhausted");
   h.displayed(next,ids);current=next;
   // Simulate process restarts by recreating from persisted state on every step.
   h=new ShuffleHistory(h.seen);
   if((i+1)%2000==0){if(cycle.size()!=2000)throw new AssertionError();cycle.clear();}
  }
  Set<String> blocked=new HashSet<>(ids);if(h.choose(ids,current,blocked,random)!=-1)throw new AssertionError("Unavailable images chosen");
  System.out.println("PASS: two 2,000-image cycles, restart persistence, no boundary repeat, failed-image exclusion");
 }
}
