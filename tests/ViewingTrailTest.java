package org.myke.tv;
import java.util.*;
public class ViewingTrailTest {
 public static void main(String[] args){
  ViewingTrail t=new ViewingTrail(Collections.emptyList(),-1);
  t.append("A");t.append("B");t.append("C");
  t.move(t.previous());if(!t.current().equals("B"))throw new AssertionError("back");
  t.move(t.previous());if(!t.current().equals("A")||t.previous()!=-1)throw new AssertionError("beginning");
  t=new ViewingTrail(t.items,t.position);t.move(t.next());
  if(!t.current().equals("B"))throw new AssertionError("restart forward");
  t.move(t.next());if(t.next()!=-1||!t.current().equals("C"))throw new AssertionError("forward edge");
  t.append("D");t.move(t.previous());if(!t.current().equals("C"))throw new AssertionError("append back");
  System.out.println("PASS: previous, forward, restart, beginning/end boundaries");
 }
}
