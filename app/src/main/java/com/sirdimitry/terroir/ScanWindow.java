package com.sirdimitry.terroir;

import java.util.*;

/** Main-thread only. One vote per camera callback, never per crop or orientation. */
final class ScanWindow {
    private final Deque<Set<String>> frames=new ArrayDeque<>();
    private final Deque<Long> times=new ArrayDeque<>();
    private long last=-1;

    void clear(){ frames.clear(); times.clear(); last=-1; }

    List<String[]> confirm(List<String[]> decoded,long sequence,long now){
        if(sequence<=last)return Collections.emptyList();
        last=sequence;
        while(!times.isEmpty()&&(frames.size()>=6||now-times.peekFirst()>3000)){
            frames.removeFirst(); times.removeFirst();
        }
        Map<String,String[]> current=new LinkedHashMap<>();
        for(String[] item:decoded){
            if(item[0].isEmpty()&&BottleReader.EGAIS.equals(item[1]))current.put(item[1],item);
            else if(WineCodes.valid(item[0]))BottleReader.remember(current,item[0],item[1]);
        }
        // A positive sighting contradicts absent alternatives. Blank frames only age votes.
        if(!current.isEmpty())for(Set<String> old:frames)old.retainAll(current.keySet());
        frames.add(new HashSet<>(current.keySet())); times.add(now);
        List<String[]> stable=new ArrayList<>();
        for(String key:current.keySet()){
            int votes=0;
            for(Set<String> frame:frames)if(frame.contains(key))votes++;
            if(votes>=3)stable.add(current.get(key));
        }
        stable.sort(Comparator.comparingInt(x->x[0].isEmpty()?2:x[1].contains("DATA_MATRIX")||x[1].contains("EAN_13")||x[1].contains("UPC_A")?0:1));
        return stable;
    }
}
