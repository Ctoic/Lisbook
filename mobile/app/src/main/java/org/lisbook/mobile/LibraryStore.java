package org.lisbook.mobile;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.util.*;

final class LibraryStore extends SQLiteOpenHelper {
    static final String[] FOLDERS={"Audiobooks","Ebooks","Courses","Videos","Documents","Inbox"};
    private final Context context;
    static final class Root {
        final String uri,name,mode;
        Root(String u,String n,String m){uri=u;name=n;mode=m;}
    }
    static final class Item {
        final String uri,name,kind,mime,root;
        final boolean available;
        Item(String u,String n,String k,String m,String r,boolean a){uri=u;name=n;kind=k;mime=m;root=r;available=a;}
    }
    LibraryStore(Context c){super(c,"mobile-library.db",null,1);context=c.getApplicationContext();}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE roots(uri TEXT PRIMARY KEY,name TEXT NOT NULL,mode TEXT NOT NULL)");
        db.execSQL("CREATE TABLE items(uri TEXT PRIMARY KEY,root TEXT NOT NULL,name TEXT NOT NULL,kind TEXT NOT NULL,mime TEXT NOT NULL,available INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE INDEX items_root ON items(root)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException("Unsupported schema upgrade");}
    static String kind(String name,String mime){
        String n=name.toLowerCase(Locale.ROOT),m=mime==null?"":mime;
        if(m.startsWith("audio/")||n.matches(".*\\.(mp3|m4a|m4b|aac|wav|flac|ogg|opus)$"))return "audio";
        if(m.startsWith("video/")||n.matches(".*\\.(mp4|mkv|webm|m4v)$"))return "video";
        if(m.equals("application/pdf")||n.endsWith(".pdf"))return "pdf";
        if(m.equals("application/epub+zip")||n.endsWith(".epub"))return "epub";
        return null;
    }
    private boolean granted(Uri uri,boolean write){
        for(android.content.UriPermission p:context.getContentResolver().getPersistedUriPermissions())
            if(p.getUri().equals(uri)&&p.isReadPermission()&&(!write||p.isWritePermission()))return true;
        return false;
    }
    boolean online(Root root){
        try{
            Uri tree=Uri.parse(root.uri);
            if(!granted(tree,false))return false;
            Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            try(Cursor c=context.getContentResolver().query(doc,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID},null,null,null)){return c!=null&&c.moveToFirst();}
        }catch(Exception e){return false;}
    }
    private List<String[]> children(Uri tree,String id){
        Uri child=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
        List<String[]> list=new ArrayList<>();
        try(Cursor c=context.getContentResolver().query(child,columns,null,null,null)){
            if(c==null)throw new IllegalStateException("Storage unavailable");
            while(c.moveToNext()){
                if(list.size()>=50000)throw new IllegalStateException("Directory limit reached");
                String documentId=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if(documentId!=null&&name!=null&&mime!=null)list.add(new String[]{documentId,name,mime});
            }
        }
        return list;
    }
    void register(Uri tree,boolean managed){
        if(!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree)||!granted(tree,managed))throw new SecurityException("Folder permission not granted");
        String rootId=DocumentsContract.getTreeDocumentId(tree);
        Uri doc=DocumentsContract.buildDocumentUriUsingTree(tree,rootId);
        String name=rootId;
        try(Cursor c=context.getContentResolver().query(doc,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)name=c.getString(0);}
        if(managed){
            List<String[]> existing=children(tree,rootId);
            for(String folder:FOLDERS)for(String[] row:existing)if(folder.equals(row[1])&&!DocumentsContract.Document.MIME_TYPE_DIR.equals(row[2]))throw new IllegalStateException("Folder name conflicts: "+folder);
            for(String folder:FOLDERS){
                boolean found=false;
                for(String[] row:existing)if(folder.equals(row[1]))found=true;
                if(!found)try{if(DocumentsContract.createDocument(context.getContentResolver(),doc,DocumentsContract.Document.MIME_TYPE_DIR,folder)==null)throw new IllegalStateException("Cannot create "+folder);}
                catch(java.io.FileNotFoundException e){throw new IllegalStateException("Storage unavailable",e);}
            }
        }
        ContentValues v=new ContentValues();v.put("uri",tree.toString());v.put("name",name);v.put("mode",managed?"managed":"referenced");
        getWritableDatabase().insertWithOnConflict("roots",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    List<Root> roots(){
        List<Root> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT uri,name,mode FROM roots ORDER BY name COLLATE NOCASE",null)){while(c.moveToNext())result.add(new Root(c.getString(0),c.getString(1),c.getString(2)));}
        return result;
    }
    int scan(Root root){
        Uri tree=Uri.parse(root.uri);
        if(!granted(tree,false))throw new SecurityException("Permission revoked; select the folder again");
        ArrayDeque<String> pending=new ArrayDeque<>();Set<String> visited=new HashSet<>();List<Item> items=new ArrayList<>();
        pending.add(DocumentsContract.getTreeDocumentId(tree));int seen=0;
        while(!pending.isEmpty()){
            String id=pending.remove();if(!visited.add(id))continue;
            for(String[] row:children(tree,id)){
                if(++seen>50000)throw new IllegalStateException("Scan limit reached; previous index retained");
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(row[2]))pending.add(row[0]);
                else{
                    String k=kind(row[1],row[2]);
                    if(k!=null)items.add(new Item(DocumentsContract.buildDocumentUriUsingTree(tree,row[0]).toString(),row[1],k,row[2],root.uri,true));
                }
            }
        }
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            db.execSQL("UPDATE items SET available=0 WHERE root=?",new Object[]{root.uri});
            for(Item item:items){
                ContentValues v=new ContentValues();v.put("uri",item.uri);v.put("root",item.root);v.put("name",item.name);v.put("kind",item.kind);v.put("mime",item.mime);v.put("available",1);
                db.insertWithOnConflict("items",null,v,SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return items.size();
    }
    List<Item> items(){
        List<Item> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT uri,name,kind,mime,root,available FROM items ORDER BY name COLLATE NOCASE LIMIT 50000",null)){
            while(c.moveToNext())result.add(new Item(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getInt(5)!=0));
        }return result;
    }
    void unlink(Root root){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{db.delete("items","root=?",new String[]{root.uri});db.delete("roots","uri=?",new String[]{root.uri});db.setTransactionSuccessful();}finally{db.endTransaction();}
        Uri uri=Uri.parse(root.uri);
        for(android.content.UriPermission p:context.getContentResolver().getPersistedUriPermissions())if(p.getUri().equals(uri)){
            int flags=(p.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)|(p.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
            try{context.getContentResolver().releasePersistableUriPermission(uri,flags);}catch(SecurityException ignored){}
        }
    }
}
