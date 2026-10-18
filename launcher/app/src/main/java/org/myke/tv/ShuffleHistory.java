package org.myke.tv;
import java.util.*;
/** Successful displays exhaust the catalog before a new shuffled cycle begins. */
final class ShuffleHistory {
    final Set<String> seen;
    ShuffleHistory(Set<String> seen){this.seen=new HashSet<>(seen);}
    int choose(List<String> ids,String current,Set<String> failed,Random random){
        List<Integer> available=new ArrayList<>();
        boolean exhausted=seen.containsAll(ids);
        for(int i=0;i<ids.size();i++){
            String id=ids.get(i);
            if(!id.equals(current)&&!failed.contains(id)&&(exhausted||!seen.contains(id)))available.add(i);
        }
        return available.isEmpty()?-1:available.get(random.nextInt(available.size()));
    }
    void displayed(String id,List<String> ids){if(seen.containsAll(ids))seen.clear();seen.add(id);}
}
