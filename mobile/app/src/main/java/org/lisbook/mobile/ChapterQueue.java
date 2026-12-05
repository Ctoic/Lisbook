package org.lisbook.mobile;
import java.util.*;
/** Process-local, bounded provider chapter inventory. No network URLs in broadcasts. */
final class ChapterQueue {
    private static final Map<String,List<LibriVox.Chapter>> known=new LinkedHashMap<String,List<LibriVox.Chapter>>(8,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<LibriVox.Chapter>> e){return size()>4;}
    };
    private static volatile List<LibriVox.Chapter> active=Collections.emptyList();
    static synchronized void remember(String book,List<LibriVox.Chapter> chapters){
        if(!DownloadStore.valid(book))return;List<LibriVox.Chapter> copy=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(LibriVox.Chapter c:chapters){if(copy.size()>=1000)break;if(book.equals(c.book)&&DownloadStore.valid(c.number)&&ids.add(c.number))copy.add(c);}
        if(!copy.isEmpty()){copy.sort(Comparator.comparingLong(c->Long.parseLong(c.number)));known.put(book,Collections.unmodifiableList(copy));}
    }
    static synchronized void activate(String book){List<LibriVox.Chapter> previous=active;List<LibriVox.Chapter> next=known.get(book);active=next!=null?next:!previous.isEmpty()&&previous.get(0).book.equals(book)?previous:Collections.emptyList();}
    static List<LibriVox.Chapter> forBook(String book){List<LibriVox.Chapter> snapshot=active;return !snapshot.isEmpty()&&snapshot.get(0).book.equals(book)?snapshot:Collections.emptyList();}
    static void clear(){active=Collections.emptyList();}
    static LibriVox.Chapter find(String book,String number){for(LibriVox.Chapter c:forBook(book))if(c.number.equals(number))return c;return null;}
}
