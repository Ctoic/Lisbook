package org.lisbook.mobile;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;

public final class NativeSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void le(DataOutputStream d,int value,int bytes)throws IOException{for(int i=0;i<bytes;i++)d.writeByte(value>>(8*i));}
    private void wav(File path)throws IOException{
        wav(path,30);
    }
    private void wav(File path,int seconds)throws IOException{
        int bytes=8000*2*seconds;
        try(DataOutputStream d=new DataOutputStream(new FileOutputStream(path))){
            d.writeBytes("RIFF");le(d,36+bytes,4);d.writeBytes("WAVEfmt ");le(d,16,4);le(d,1,2);le(d,1,2);le(d,8000,4);le(d,16000,4);le(d,2,2);le(d,16,2);d.writeBytes("data");le(d,bytes,4);d.write(new byte[bytes]);
        }
    }
    private static void waitFor(java.util.function.BooleanSupplier condition,String label)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+20000;
        while(SystemClock.elapsedRealtime()<deadline){if(condition.getAsBoolean())return;Thread.sleep(200);}
        throw new AssertionError("Timed out: "+label);
    }
    private void capture(Context c,Activity activity,String name)throws IOException{
        // Capture the actual laid-out application window, not a launcher/OS overlay.
        AtomicReference<android.graphics.Bitmap> rendered=new AtomicReference<>();runOnMainSync(()->{android.view.View view=activity.getWindow().getDecorView();require(view.isShown()&&view.getWidth()>0&&view.getHeight()>0,"Application view not laid out");android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(view.getWidth(),view.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);view.draw(new android.graphics.Canvas(bitmap));rendered.set(bitmap);});android.graphics.Bitmap bitmap=rendered.get();
        saveScreenshot(c,bitmap,name);
    }
    private void saveScreenshot(Context c,android.graphics.Bitmap bitmap,String name)throws IOException{
        require(bitmap!=null,"Screenshot unavailable");
        try(FileOutputStream out=new FileOutputStream(new File(c.getCacheDir(),name+".png"))){require(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out),"Screenshot encode failed");}
        finally{bitmap.recycle();}
    }
    private boolean contains(android.view.View v,String expected){
        if(v instanceof android.widget.TextView&&((android.widget.TextView)v).getText().toString().contains(expected))return true;
        if(v.getContentDescription()!=null&&v.getContentDescription().toString().equals(expected))return true;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),expected))return true;}
        return false;
    }
    private void visibleText(Activity a,String expected){
        runOnMainSync(()->require(contains(a.getWindow().getDecorView(),expected),"Missing UI element: "+expected));
    }
    private void tapDescription(Activity activity,String caption){
        runOnMainSync(()->{
            android.view.View item=describedAction(activity,caption);
            require(item!=null&&item.performClick(),"Missing action: "+caption);
        });
    }
    private android.view.View describedAction(Activity activity,String caption){
        java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
        activity.getWindow().getDecorView().findViewsWithText(matches,caption,android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        for(android.view.View item:matches){
            if(caption.contentEquals(item.getContentDescription())&&item.isShown()&&item.isClickable())return item;
        }
        return null;
    }
    private boolean hasSelectedTab(Activity activity,String caption){
        java.util.concurrent.atomic.AtomicBoolean selected=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->{
            android.view.View item=describedAction(activity,caption);
            selected.set(item!=null&&item.isSelected());
        });
        return selected.get();
    }
    private void reviewBottomNav(Activity activity){
        runOnMainSync(()->{
            android.content.res.Configuration largerText=new android.content.res.Configuration(activity.getResources().getConfiguration());
            largerText.fontScale=1.4f;
            MobileUi ui=new MobileUi(activity.createConfigurationContext(largerText));
            android.widget.LinearLayout bar=ui.nav("Read",tab->{},false);
            int width=ui.dp(320);
            bar.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
            bar.layout(0,0,width,bar.getMeasuredHeight());
            require(bar.getChildCount()==5,"five bottom navigation destinations");
            int previousRight=0,iconTop=-1;
            for(int i=0;i<bar.getChildCount();i++){
                android.view.ViewGroup tab=(android.view.ViewGroup)bar.getChildAt(i);
                require(tab.getWidth()>=ui.dp(48)&&tab.getHeight()>=ui.dp(48),"48 dp bottom tab touch target");
                require(tab.getLeft()>=previousRight&&tab.getRight()<=width,"tab targets do not overlap");
                require(tab.isSelected()==(i==3),"one programmatically selected tab");
                android.view.View icon=tab.getChildAt(0);
                if(iconTop<0)iconTop=tab.getTop()+icon.getTop();
                require(iconTop==tab.getTop()+icon.getTop(),"bottom icons align with larger text");
                android.text.Layout label=((android.widget.TextView)tab.getChildAt(1)).getLayout();
                for(int line=0;line<label.getLineCount();line++)require(label.getEllipsisCount(line)==0,"larger navigation label fits");
                previousRight=tab.getRight();
            }
        });
    }
    private void tapText(Activity activity,String text){
        runOnMainSync(()->{
            java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
            activity.getWindow().getDecorView().findViewsWithText(matches,text,android.view.View.FIND_VIEWS_WITH_TEXT);
            for(android.view.View view:matches){
                if(!(view instanceof android.widget.TextView)
                    ||!text.contentEquals(((android.widget.TextView)view).getText())||!view.isShown())continue;
                while(!view.isClickable()&&view.getParent() instanceof android.view.View)view=(android.view.View)view.getParent();
                if(view.isClickable()&&view.performClick())return;
            }
            throw new AssertionError("Missing action: "+text);
        });
    }
    private static android.webkit.WebView visibleWebView(android.view.View view){
        if(!view.isShown())return null;
        if(view instanceof android.webkit.WebView)return (android.webkit.WebView)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.webkit.WebView child=visibleWebView(group.getChildAt(i));
                if(child!=null)return child;
            }
        }
        return null;
    }
    private static final String VIDEO_FIXTURE="GkXfo59ChoEBQveBAULygQRC84EIQoKEd2VibUKHgQJChYECGFOAZwEAAAAAAAUUEU2bdLpNu4tTq4QVSalmU6yBoU27i1OrhBZUrmtTrIHWTbuMU6uEElTDZ1OsggEjTbuMU6uEHFO7a1OsggT+7AEAAAAAAABZAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAVSalmsCrXsYMPQkBNgIxMYXZmNjEuNy4xMDNXQYxMYXZmNjEuNy4xMDNEiYhAp3AAAAAAABZUrmvIrgEAAAAAAAA/14EBc8WIHqIYkv+jykKcgQAitZyDdW5kiIEAhoVWX1ZQOIOBASPjg4QF9eEA4JCwgaC6gXiagQJVsIRVuYEBElTDZ/tzc59jwIBnyJlFo4dFTkNPREVSRIeMTGF2ZjYxLjcuMTAzc3PWY8CLY8WIHqIYkv+jykJnyKFFo4dFTkNPREVSRIeUTGF2YzYxLjE5LjEwMSBsaWJ2cHhnyKFFo4hEVVJBVElPTkSHkzAwOjAwOjAzLjAwMDAwMDAwMAAfQ7Z1Q1XngQCj3oEAAIAwBwCdASqgAHgAAEcIhYWIhYSIAgICdaoD+AP6AgbD7wUQnFLSoTilpUJxS0qE4paVCcUtKhOKWlQnFLSoTilpUJsA/v1u8//itYdZxf+K3//TZPFXjP/piwCjmIEAZAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQDIABECAAUQrAAYABhYL/QACICBDLAAo5iBASwAEQIABRCsABgAGFgv9AAIgIEMsACjmIEBkAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQH0ABECAAUQrAAYABhYL/QACICBDLAAo5iBAlgAEQIABRCsABgAGFgv9AAIgIEMsACjmIECvAARAgAFEBAUYABhYL/QACICBDLAAKOYgQMgABECAAUQrAAYABhYL/QACICBDLAAo5iBA4QAEQIABRCsABgAGFgv9AAIgIEMsACjmIED6AARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQRMABECAAUQrAAYABhYL/QACICBDLAAo5iBBLAAEQIABRCsABgAGFgv9AAIgIEMsACjmIEFFAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQV4ABECAAUQrAAYABhYL/QACICBDLAAo5iBBdwAEQIABRCsABgAGFgv9AAIgIEMsACjmIEGQAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQakABECAAUQrAAYABhYL/QACICBDLAAo5iBBwgAEQIABRAQFGAAYWC/0AAiAgQywACjmIEHbAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQfQABECAAUQrAAYABhYL/QACICBDLAAo5iBCDQAEQIABRCsABgAGFgv9AAIgIEMsACjmIEImAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQj8ABECAAUQrAAYABhYL/QACICBDLAAo5iBCWAAEQIABRCsABgAGFgv9AAIgIEMsACjmIEJxAARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQooABECAAUQrAAYABhYL/QACICBDLAAo5iBCowAEQIABRCsABgAGFgv9AAIgIEMsACjmIEK8AARAgAFEKwAGAAYWC/0AAiAgQywAKOYgQtUABECAAUQEBRgAGFgv9AAIgIEMsAAHFO7a5G7j7OBALeK94EB8YIBo/CBAw==";
    private void reviewVideoPlayback(Context c)throws Exception{
        c.getSharedPreferences("video-progress",Context.MODE_PRIVATE).edit().clear().commit();
        File clip=new File(c.getCacheDir(),"smoke.webm");
        try(FileOutputStream out=new FileOutputStream(clip)){
            out.write(android.util.Base64.decode(VIDEO_FIXTURE,android.util.Base64.NO_WRAP));
        }
        VideoActivity video=(VideoActivity)startActivitySync(new Intent(c,VideoActivity.class)
            .setData(Uri.parse("content://org.lisbook.mobile.fixture/sample.webm"))
            .putExtra("title","Synthetic WebM").putExtra("mime","video/webm")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION));
        try{
            waitFor(()->hasWindowFocus(video),"video activity receives focus");
            waitFor(()->{
                java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(()->{android.view.View action=describedAction(video,"Lecture");ready.set(action!=null&&action.isEnabled()&&video.renderedFrame());});
                return ready.get();
            },"native WebM decoded first frame");
            tapDescription(video,"Lecture");
            waitFor(()->videoState(video,true,200),"native WebM playback advances");
            tapDescription(video,"Pause");
            waitFor(()->videoState(video,false,200),"native WebM pause");
            runOnMainSync(()->{
                android.view.View root=video.getWindow().getDecorView();
                java.util.ArrayList<android.view.View> views=new java.util.ArrayList<>();
                root.findViewsWithText(views,"Position de lecture",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                require(views.size()==1&&views.get(0) instanceof android.widget.SeekBar,"video seek control");
                android.widget.SeekBar bar=(android.widget.SeekBar)views.get(0);
                require(bar.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),progressArgs(500f)),"accessible seek accepted");
            });
            waitFor(()->videoState(video,false,1200),"native WebM seek");
            tapDescription(video,"Lecture");
            waitFor(()->videoState(video,true,1700),"native WebM resumes");
            tapDescription(video,"Pause");
            waitFor(()->videoState(video,false,1700),"native playback paused before fullscreen");
            tapDescription(video,"Couper le son");
            waitFor(()->hasDescription(video,"Rétablir le son"),"native mute control");
            tapDescription(video,"Rétablir le son");
            tapDescription(video,"Plein écran");
            waitFor(()->hasDescription(video,"Quitter le plein écran"),"native fullscreen entry");
            waitFor(()->nativeVideoOverlay(video),"native central transport overlay and full-size stage");
            runOnMainSync(()->require(video.primaryControlStyled()&&video.videoControlsVisible(),"native primary button and paused controls visible"));
            runOnMainSync(video::onBackPressed);
            waitFor(()->hasDescription(video,"Plein écran"),"native fullscreen Back restores controls");
            android.util.Log.i("LisbookSmoke","PASS: native WebM first frame, playback, pause, seek, resume and fullscreen");
        }finally{
            runOnMainSync(video::finish);waitForIdleSync();
        }
        VideoActivity reopened=(VideoActivity)startActivitySync(new Intent(c,VideoActivity.class)
            .setData(Uri.parse("content://org.lisbook.mobile.fixture/sample.webm"))
            .putExtra("title","Synthetic WebM").putExtra("mime","video/webm")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION));
        try{
            waitFor(()->videoState(reopened,false,1700),"native persisted video position after reopening");
            android.util.Log.i("LisbookSmoke","PASS: native video persisted position");
        }finally{runOnMainSync(reopened::finish);waitForIdleSync();clip.delete();c.getSharedPreferences("video-progress",Context.MODE_PRIVATE).edit().clear().apply();}
    }
    private boolean nativeVideoOverlay(VideoActivity video){java.util.concurrent.atomic.AtomicBoolean ok=new java.util.concurrent.atomic.AtomicBoolean();runOnMainSync(()->ok.set(video.immersiveOverlay()));return ok.get();}
    private Bundle progressArgs(float value){Bundle args=new Bundle();args.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,value);return args;}
    private boolean videoState(VideoActivity video,boolean playing,long min){
        java.util.concurrent.atomic.AtomicBoolean result=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->result.set(video.playing()==playing&&video.playbackPosition()>=min));
        return result.get();
    }
    private boolean hasDescription(Activity activity,String label){
        java.util.concurrent.atomic.AtomicBoolean present=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->present.set(describedAction(activity,label)!=null));
        return present.get();
    }
    private boolean videoSystemFullscreen(Activity activity){
        java.util.concurrent.atomic.AtomicBoolean full=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->{int flags=activity.getWindow().getDecorView().getSystemUiVisibility();full.set((flags&android.view.View.SYSTEM_UI_FLAG_FULLSCREEN)!=0&&(flags&android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)!=0);});
        return full.get();
    }
    private void reviewWebVideo(Context c,Activity activity)throws Exception{
        String script="(()=>{const file=new File([Uint8Array.from(atob('"+VIDEO_FIXTURE+"'),c=>c.charCodeAt(0))],'Mobile video.webm',{type:'video/webm'});const transfer=new DataTransfer();transfer.items.add(file);const input=document.getElementById('reader-file');input.files=transfer.files;input.dispatchEvent(new Event('change',{bubbles:true}));})()";
        runOnMainSync(()->visibleWebView(activity.getWindow().getDecorView()).evaluateJavascript(script,null));
        waitForWeb(activity,"document.querySelector('#reader-video')?.videoWidth===160 && !!document.querySelector('.video-options button[data-video-action=\\\"video.fullscreen\\\"] svg')","Android embedded video is decoded and uses compact icons");
        runOnMainSync(()->visibleWebView(activity.getWindow().getDecorView()).evaluateJavascript("document.querySelector('[data-video-action=\\\"video.fullscreen\\\"]').click()",null));
        waitForWeb(activity,"document.getElementById('reader-video-panel').classList.contains('video-viewport-fullscreen') && Math.abs(document.getElementById('reader-video-panel').getBoundingClientRect().width-innerWidth)<2","Android WebView video fills its viewport");
        waitFor(()->videoSystemFullscreen(activity),"Android video hides system bars");
        waitForWeb(activity,"(()=>{const p=document.getElementById(\'reader-video-panel\'),v=p.querySelector(\'video\'),b=p.querySelector(\'.video-primary-action\');return getComputedStyle(p).backgroundColor===\'rgb(0, 0, 0)\'&&getComputedStyle(b).backgroundColor===\'rgb(255, 255, 255)\'&&Math.abs(v.getBoundingClientRect().height-innerHeight)<2})()","Android fullscreen black canvas, legible central control and full-size video");
        saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-video-fullscreen");
        runOnMainSync(activity::onBackPressed);
        waitForWeb(activity,"!document.getElementById('reader-video-panel').classList.contains('video-viewport-fullscreen') && !document.getElementById('reader-video-panel').hidden","Android Back exits fullscreen without closing video");
        waitFor(()->!videoSystemFullscreen(activity),"Android video restores system bars");
        runOnMainSync(()->visibleWebView(activity.getWindow().getDecorView()).evaluateJavascript("document.getElementById('reader-close-video').click()",null));
        waitForWeb(activity,"document.getElementById('reader-video-panel').hidden","Embedded video closes cleanly");
        android.util.Log.i("LisbookSmoke","PASS: Android WebView compact video controls, immersive fullscreen and system Back");
    }
    private void reviewReadingHub(Context c,Activity activity)throws Exception{
        waitForReaderWindow(c,activity,"reader host receives window focus before opening EPUB");
        tapDescription(activity,"Lecture");
        waitForWeb(activity,"location.pathname === '/reader.html' && document.documentElement.classList.contains('android-shell') && !!document.querySelector('#reader-open-file') && document.documentElement.scrollWidth <= innerWidth + 1","Reading hub at the Android viewport");
        saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-reading");
        reviewWebVideo(c,activity);
        ByteArrayOutputStream epub=new ByteArrayOutputStream();
        writeEpubFixture(epub);
        String base64=android.util.Base64.encodeToString(epub.toByteArray(),android.util.Base64.NO_WRAP);
        String importScript="(()=>{const file=new File([Uint8Array.from(atob('"+base64+"'),c=>c.charCodeAt(0))],'Parcours local.epub',{type:'application/epub+zip'});const transfer=new DataTransfer();transfer.items.add(file);document.getElementById('reader-keep').checked=true;const input=document.getElementById('reader-file');input.files=transfer.files;input.dispatchEvent(new Event('change',{bubbles:true}));})()";
        runOnMainSync(()->visibleWebView(activity.getWindow().getDecorView()).evaluateJavascript(importScript,null));
        waitForWeb(activity,"document.body.classList.contains('reading-mode') && document.querySelector('#chapter-title')?.textContent === 'Navigation fixture chapter'","imported EPUB is open");
        waitFor(()->new ReadingState(c).webDocument()!=null,"saved local document is available to Home");
        saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-epub");
        waitForReaderWindow(c,activity,"reader window receives system Back");
        // Keep the real hardware-Back assertion; capture the actual reader state
        // if Android or WebView consumes the event instead of closing the book.
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        try{
            waitForWeb(activity,"!document.body.classList.contains('reading-mode')","imported document returns to the reading tab");
        }catch(AssertionError error){
            AtomicReference<String> state=new AtomicReference<>();
            java.util.concurrent.CountDownLatch diagnostic=new java.util.concurrent.CountDownLatch(1);
            runOnMainSync(()->{
                android.webkit.WebView reader=visibleWebView(activity.getWindow().getDecorView());
                if(reader==null){state.set("No visible WebView");diagnostic.countDown();return;}
                reader.evaluateJavascript("JSON.stringify({path:location.pathname,reading:document.body.classList.contains('reading-mode'),focus:document.body.classList.contains('reader-focus'),active:document.activeElement?.id,panelHidden:document.getElementById('reader-panel')?.hidden,exitBusy:document.getElementById('reader-exit')?.getAttribute('aria-busy'),exitDisabled:document.getElementById('reader-exit')?.disabled,exitLabel:!!document.querySelector('#reader-exit .reader-exit-label')})",value->{state.set(value);diagnostic.countDown();});
            });
            diagnostic.await(3,java.util.concurrent.TimeUnit.SECONDS);
            String diagnosticState=String.valueOf(state.get());
            AssertionError failure=new AssertionError(error.getMessage()+"; Reader Back diagnostic: "+diagnosticState+"; activity focus="+hasWindowFocus(activity),error);
            try{saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-reader-back-failure");}catch(Exception captureError){failure.addSuppressed(captureError);}
            throw failure;
        }
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitFor(()->hasSelectedTab(activity,"Accueil"),"system Back from the reading tab returns home");
        tapDescription(activity,"Reprendre Parcours local.epub");
        waitForWeb(activity,"location.search.includes('from=home') && document.body.classList.contains('reading-mode') && document.querySelector('#chapter-title')?.textContent === 'Navigation fixture chapter'","Home reopens the exact IndexedDB document");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitFor(()->hasSelectedTab(activity,"Accueil"),"resuming an import from Home returns to Home");
    }
    private void waitForWeb(Activity activity,String expression,String label)throws Exception{
        AtomicReference<String> ready=new AtomicReference<>();
        waitFor(()->{
            runOnMainSync(()->{
                android.webkit.WebView web=visibleWebView(activity.getWindow().getDecorView());
                if(web!=null)web.evaluateJavascript(expression,ready::set);
            });
            return "true".equals(ready.get());
        },label);
    }
    private void reviewLibraryScroll(Context c,DownloadStore downloads)throws Exception{
        for(int id=200;id<222;id++){
            String book=String.valueOf(id);
            File folder=downloads.folder(book,"1");
            require(folder.mkdirs()||folder.isDirectory(),"shelf fixture folder");
            java.nio.file.Files.copy(downloads.audio("123","1").toPath(),downloads.audio(book,"1").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            try(FileOutputStream out=new FileOutputStream(new File(folder,"metadata.json"))){
                out.write(new org.json.JSONObject().put("book",book).put("number","1").put("bookTitle","ZZ Livre "+id).put("title","Chapitre").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        Activity library=startActivitySync(new Intent(c,LibraryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            waitForIdleSync();
            waitFor(()->hasText(library,"28 éléments"),"large library fixture");
            require(!hasText(library,"ZZ Livre 221"),"library starts with a bounded batch");
            AtomicReference<android.widget.ScrollView> shelfRef=new AtomicReference<>();
            runOnMainSync(()->{
                android.view.View root=library.getWindow().getDecorView();
                java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
                root.findViewsWithText(matches,"Afficher plus de livres",android.view.View.FIND_VIEWS_WITH_TEXT);
                require(!matches.isEmpty()&&matches.get(0).isShown(),"manual more-books fallback");
                android.view.ViewParent parent=matches.get(0).getParent();
                while(parent!=null&&!(parent instanceof android.widget.ScrollView))parent=parent.getParent();
                require(parent instanceof android.widget.ScrollView,"scrolling library");
                android.widget.ScrollView shelf=(android.widget.ScrollView)parent;
                shelfRef.set(shelf);
                shelf.scrollTo(0,shelf.getChildAt(0).getHeight());
            });
            waitFor(()->hasText(library,"ZZ Livre 221"),"library appends books at the end of a scroll");
            reviewStorageBack(library,shelfRef.get());
            reviewSourceReaderReturn(c,library);
        }finally{
            runOnMainSync(library::finish);
            waitForIdleSync();
            for(int id=200;id<222;id++)downloads.remove(String.valueOf(id),"1");
        }
    }
    private void reviewStorageBack(Activity library,android.widget.ScrollView shelf)throws Exception{
        java.util.concurrent.atomic.AtomicInteger position=new java.util.concurrent.atomic.AtomicInteger();
        runOnMainSync(()->position.set(shelf.getScrollY()));
        require(position.get()>0,"library has scrolled before opening storage");
        ActivityMonitor monitor=addMonitor(LibraryActivity.class.getName(),null,false);
        tapDescription(library,"Gérer la bibliothèque");
        waitFor(()->{
            android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root==null)return false;
            for(android.view.accessibility.AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText("Gérer les dossiers")){
                if(node.getText()!=null&&"Gérer les dossiers".contentEquals(node.getText())
                    &&node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return true;
            }
            return false;
        },"storage action in the library menu");
        Activity storage=waitForMonitorWithTimeout(monitor,8000);
        require(storage!=null&&storage!=library,"storage is a separate screen");
        waitFor(()->hasText(storage,"Dossiers de la bibliothèque"),"storage screen title");
        visibleText(storage,"Lier un dossier");
        waitForIdleSync();
        capture(storage,storage,"mobile-storage");
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitFor(()->hasWindowFocus(library),"system Back restores the same library activity");
        runOnMainSync(()->require(shelf.getScrollY()==position.get(),"back preserves library scroll position"));
    }
    // AOSP Launcher3 can display an ANR dialog above an otherwise healthy
    // instrumented activity on slow CI emulators. Recover only that identified
    // external dialog; never dismiss an ANR from Lisbook or another process.
    private boolean launcherAnrRecovered;
    private String shellOutput(String command)throws IOException{
        try(android.os.ParcelFileDescriptor.AutoCloseInputStream in=
                new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command));
            BufferedReader reader=new BufferedReader(new InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8))){
            StringBuilder output=new StringBuilder();String line;
            while((line=reader.readLine())!=null)output.append(line).append('\n');
            return output.toString();
        }
    }
    private boolean recoverLauncherAnr(Context c,Activity activity)throws Exception{
        if(launcherAnrRecovered||hasWindowFocus(activity))return false;
        java.util.concurrent.atomic.AtomicBoolean healthy=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->healthy.set(!activity.isFinishing()&&!activity.isDestroyed()&&activity.getWindow().getDecorView().isShown()));
        if(!healthy.get())return false;
        String windows=shellOutput("dumpsys window");
        boolean launcherDialog=false,lisbookFocused=false;
        for(String line:windows.split("\n")){
            String trimmed=line.trim();
            if(trimmed.startsWith("mCurrentFocus=")&&trimmed.contains("Application Not Responding: com.android.launcher3}"))launcherDialog=true;
            if(trimmed.startsWith("mFocusedApp=")&&trimmed.contains(c.getPackageName()+"/"))lisbookFocused=true;
        }
        if(!launcherDialog||!lisbookFocused)return false;
        launcherAnrRecovered=true;
        android.util.Log.w("LisbookSmoke","CI infrastructure recovery: focused Launcher3 ANR over the existing Lisbook activity");
        try{saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-launcher-anr");}
        catch(IOException|RuntimeException captureError){android.util.Log.w("LisbookSmoke","Launcher ANR screenshot unavailable",captureError);}
        // Recheck the precise overlay before force-stopping only the test
        // emulator's launcher. Do not relaunch Lisbook or skip any assertion.
        if(hasWindowFocus(activity))return true;
        String current=shellOutput("dumpsys window");
        boolean stillLauncher=false;
        for(String line:current.split("\n"))if(line.trim().startsWith("mCurrentFocus=")&&line.contains("Application Not Responding: com.android.launcher3}"))stillLauncher=true;
        if(!stillLauncher)return true;
        String result=shellOutput("am force-stop com.android.launcher3");
        android.util.Log.i("LisbookSmoke","Launcher3 recovery result: "+result.trim());
        return true;
    }
    private void waitForReaderWindow(Context c,Activity activity,String label)throws Exception{
        try{
            try{waitFor(()->hasWindowFocus(activity),label);}
            catch(AssertionError first){
                if(!recoverLauncherAnr(c,activity))throw first;
                // Require the same activity to regain real focus. The hardware
                // Back, fullscreen, EPUB and persistence assertions still run.
                waitFor(()->hasWindowFocus(activity),label+" after external Launcher3 recovery");
                android.util.Log.i("LisbookSmoke","CI infrastructure recovery: same Lisbook window regained focus");
            }
        }catch(AssertionError failure){
            try{saveScreenshot(c,getUiAutomation().takeScreenshot(),"mobile-reader-back-failure");}
            catch(Exception captureError){failure.addSuppressed(captureError);}
            try{
                AtomicReference<String> state=new AtomicReference<>();
                runOnMainSync(()->state.set("finishing="+activity.isFinishing()+", destroyed="+activity.isDestroyed()
                    +", decorShown="+activity.getWindow().getDecorView().isShown()
                    +", flags="+activity.getWindow().getAttributes().flags
                    +", windowFocus="+activity.hasWindowFocus()));
                StringBuilder diagnostic=new StringBuilder(state.get());
                try(android.os.ParcelFileDescriptor.AutoCloseInputStream in=
                        new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("dumpsys window"));
                    BufferedReader reader=new BufferedReader(new InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8))){
                    String line;
                    while((line=reader.readLine())!=null){
                        if(line.contains("mCurrentFocus")||line.contains("mFocusedApp")||line.contains("mTopFocusedDisplayId")
                            ||line.contains("mObscuringWindow")||line.contains("mShowingLockscreen")||line.contains("mKeyguardShowing")){
                            if(diagnostic.length()<4096)diagnostic.append("\n").append(line.trim());
                        }
                    }
                }
                throw new AssertionError(failure.getMessage()+"; "+diagnostic,failure);
            }catch(IOException|RuntimeException diagnosticError){
                failure.addSuppressed(diagnosticError);
                throw failure;
            }
        }
    }
    private boolean hasWindowFocus(Activity activity){
        java.util.concurrent.atomic.AtomicBoolean focused=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->focused.set(activity.hasWindowFocus()));
        return focused.get();
    }
    private void reviewSourceReaderReturn(Context c,Activity library)throws Exception{
        DocumentStore store=new DocumentStore(c);
        String key=DocumentStore.id("test-reader-return");
        File dir=store.dir(key);
        require(dir.mkdirs()||dir.isDirectory(),"reader return fixture directory");
        writeEpubFixture(new FileOutputStream(store.file(key,"epub")));
        try(FileOutputStream out=new FileOutputStream(new File(dir,"metadata.json"))){
            out.write(new org.json.JSONObject().put("key",key).put("kind","epub").put("title","Navigation fixture").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        try{
            for(boolean toolbar:new boolean[]{true,false}){
                ActivityMonitor monitor=addMonitor(MainActivity.class.getName(),null,false);
                runOnMainSync(()->EbookActivity.open(library,key));
                Activity reader=waitForMonitorWithTimeout(monitor,8000);
                require(reader!=null,"dedicated native reader opens");
                waitForWeb(reader,"document.body.classList.contains('reading-mode') && document.querySelector('#chapter-title')?.textContent === 'Navigation fixture chapter'","native document is open");
                if(toolbar){
                    waitForWeb(reader,"document.querySelector('#reader-exit')?.textContent.trim() === 'Retour'","reader shows a labelled return");
                    runOnMainSync(()->visibleWebView(reader.getWindow().getDecorView()).evaluateJavascript("document.getElementById('reader-exit').click()",null));
                }else sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
                waitFor(()->hasWindowFocus(library),"reader return restores its source library");
            }
        }finally{
            store.remove(key);
        }
    }
    private void writeEpubFixture(OutputStream output)throws IOException{
        java.util.Map<String,String> files=java.util.Map.of(
            "mimetype","application/epub+zip",
            "META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>",
            "OPS/book.opf","<package><manifest><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='a'/></spine></package>",
            "OPS/a.xhtml","<html><body><h1>Navigation fixture chapter</h1><p>Sample page.</p></body></html>");
        try(java.util.zip.ZipOutputStream epub=new java.util.zip.ZipOutputStream(output)){
            for(java.util.Map.Entry<String,String> file:files.entrySet()){
                epub.putNextEntry(new java.util.zip.ZipEntry(file.getKey()));
                epub.write(file.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                epub.closeEntry();
            }
        }
    }
    private boolean hasText(Activity activity,String expected){
        java.util.concurrent.atomic.AtomicBoolean found=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->found.set(contains(activity.getWindow().getDecorView(),expected)));
        return found.get();
    }
    private void reviewEbookSearch(Context context)throws Exception{
        EbookActivity catalogue=(EbookActivity)startActivitySync(new Intent(context,EbookActivity.class)
            .putExtra("ui_test_no_network",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            java.util.concurrent.atomic.AtomicBoolean failSecondPage=new java.util.concurrent.atomic.AtomicBoolean(true);
            runOnMainSync(()->catalogue.setSearchLoaderForTest((archive,query,language,page)->{
                if(page==2&&failSecondPage.getAndSet(false))throw new IOException("Synthetic catalogue interruption");
                String title=page==1?"Document du premier résultat":"Document du second résultat";
                return new EbookCatalog.Page(java.util.Collections.singletonList(new EbookCatalog.Entry(String.valueOf(page),title,"Autrice de test")),page==1);
            }));
            tapText(catalogue,"Rechercher");
            waitFor(()->hasText(catalogue,"1 livre · page 1"),"initial ebook catalogue results");
            waitForIdleSync();
            capture(context,catalogue,"mobile-ebooks");
            tapText(catalogue,"Suivant");
            waitFor(()->hasText(catalogue,"Les résultats précédents restent affichés."),"ebook catalogue interruption");
            visibleText(catalogue,"Document du premier résultat");
            tapText(catalogue,"Réessayer");
            waitFor(()->hasText(catalogue,"1 livre · page 2"),"ebook catalogue retries the requested page");
            visibleText(catalogue,"Document du second résultat");
            tapText(catalogue,"Précédent");
            waitFor(()->hasText(catalogue,"1 livre · page 1"),"ebook catalogue returns to the previous page");
        }finally{runOnMainSync(catalogue::finish);waitForIdleSync();}
    }
    private void reviewOfflineBook(Context context)throws Exception{
        Activity downloads=startActivitySync(new Intent(context,DownloadsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity selectedBook=null;
        ActivityMonitor monitor=addMonitor(LibraryActivity.class.getName(),null,false);
        try{
            waitFor(()->hasText(downloads,"Chapitres hors ligne : Fixture book 124"),"downloaded books are listed");
            waitForIdleSync();
            capture(context,downloads,"mobile-downloads");
            tapDescription(downloads,"Chapitres hors ligne : Fixture book 124");
            selectedBook=waitForMonitorWithTimeout(monitor,8000);
            require(selectedBook!=null,"the selected downloaded book opens");
            Activity book=selectedBook;
            waitFor(()->hasText(book,"Écouter hors ligne : Chapter one"),"the downloaded chapter is available");
            visibleText(book,"Fixture book 124");
            require(!hasText(book,"Offline regression book"),"only the selected downloaded book is displayed");
            tapDescription(book,"Retour à l’écran précédent");
            waitFor(()->hasWindowFocus(downloads),"closing the downloaded book returns to the downloads list");
        }finally{
            removeMonitor(monitor);
            if(selectedBook!=null)runOnMainSync(selectedBook::finish);
            runOnMainSync(downloads::finish);
            waitForIdleSync();
        }
    }
    private void reviewCatalogueScroll(DiscoverActivity discover,java.util.List<LibriVox.Book> cached)throws Exception{
        java.util.List<LibriVox.Book> first=new java.util.ArrayList<>(cached);
        for(int n=first.size();n<LibriVox.PAGE;n++){
            first.add(new LibriVox.Book(new org.json.JSONObject().put("id",String.valueOf(300+n)).put("title","Catalogue "+n)));
        }
        LibriVox.Book last=new LibriVox.Book(new org.json.JSONObject().put("id","399").put("title","Dernier livre du catalogue"));
        java.util.concurrent.atomic.AtomicInteger requests=new java.util.concurrent.atomic.AtomicInteger();
        AtomicReference<android.widget.ListView> list=new AtomicReference<>();
        runOnMainSync(()->{
            android.view.View root=discover.getWindow().getDecorView();
            java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
            root.findViewsWithText(matches,"Résultats du catalogue",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            require(!matches.isEmpty()&&matches.get(0) instanceof android.widget.ListView,"recycled catalogue list");
            list.set((android.widget.ListView)matches.get(0));
            discover.setCatalogueLoaderForTest((field,query,offset)->{
                requests.incrementAndGet();
                if(offset==0)return new LibriVox.CataloguePage(first,true);
                if(offset==LibriVox.PAGE)return new LibriVox.CataloguePage(java.util.Arrays.asList(first.get(first.size()-1),last),false);
                throw new IllegalStateException("Unexpected catalogue offset: "+offset);
            });
        });
        waitFor(()->{
            java.util.concurrent.atomic.AtomicBoolean loaded=new java.util.concurrent.atomic.AtomicBoolean();
            runOnMainSync(()->loaded.set(list.get().getCount()>6));
            return loaded.get();
        },"first catalogue page is longer than one viewport");
        require(requests.get()==1,"catalogue waits for the list to approach the end");
        waitFor(()->{
            runOnMainSync(()->list.get().setSelection(list.get().getCount()-2));
            return hasText(discover,"21 livres audio vérifiés · Fin des résultats");
        },"catalogue scroll loads and deduplicates the last page");
        require(requests.get()==2,"catalogue stops requesting pages at the end");
        reviewCatalogueBack(discover,list.get(),last);
    }
    private void reviewAudioDetails(Context context,DiscoverActivity discover,LibriVox.Book book)throws Exception{
        java.util.List<LibriVox.Chapter> chapters=new java.util.ArrayList<>();
        String[] names={"Chapter one","Chapter two","The old harbour","The letter","Nightfall","A new departure"};
        for(int i=0;i<names.length;i++){
            chapters.add(new LibriVox.Chapter(book,new org.json.JSONObject().put("title",names[i])
                .put("listen_url","https://archive.org/download/test/chapter"+(i+1)+".mp3"),i));
        }
        runOnMainSync(()->discover.setDetailLoaderForTest(id->new DiscoverActivity.BookDetail(book,chapters)));
        tapText(discover,book.title);
        waitFor(()->hasText(discover,"6 chapitres"),"audiobook chapters are displayed");
        waitForIdleSync();
        runOnMainSync(()->{
            MobileUi ui=new MobileUi(discover);
            android.view.View play=describedAction(discover,"Écouter en ligne Chapter two");
            android.view.View download=describedAction(discover,"Télécharger Chapter two");
            require(play!=null&&download!=null,"separate chapter actions");
            require(play.getWidth()>=ui.dp(48)&&download.getWidth()>=ui.dp(48),"48 dp chapter action targets");
            require(play.getRight()<=download.getLeft(),"chapter actions have separate targets");
        });
        capture(context,discover,"mobile-audio-detail");
        tapDescription(discover,"Retour au catalogue");
        waitFor(()->hasText(discover,"Livres audio, ebooks et documents."),"audiobook details return to the catalogue");
    }
    private void reviewCatalogueBack(DiscoverActivity discover,android.widget.ListView list,LibriVox.Book book)throws Exception{
        java.util.concurrent.atomic.AtomicInteger position=new java.util.concurrent.atomic.AtomicInteger();
        runOnMainSync(()->{
            position.set(list.getFirstVisiblePosition());
            discover.setDetailLoaderForTest(id->new DiscoverActivity.BookDetail(book,java.util.Collections.emptyList()));
        });
        tapText(discover,book.title);
        waitFor(()->hasText(discover,"Aucun chapitre disponible"),"book details load");
        tapDescription(discover,"Retour au catalogue");
        waitFor(()->catalogueAt(list,position.get()),"visible Back restores catalogue scroll position");

        java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch reply=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch completed=new java.util.concurrent.CountDownLatch(1);
        runOnMainSync(()->discover.setDetailLoaderForTest(id->{
            started.countDown();
            try{reply.await(5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){}
            completed.countDown();
            return new DiscoverActivity.BookDetail(book,java.util.Collections.emptyList());
        }));
        tapText(discover,book.title);
        try{
            require(started.await(5,java.util.concurrent.TimeUnit.SECONDS),"detail request is pending");
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            waitFor(()->catalogueAt(list,position.get()),"system Back returns while a detail request is pending");
        }finally{reply.countDown();}
        require(completed.await(5,java.util.concurrent.TimeUnit.SECONDS),"late detail response returned");
        waitForIdleSync();
        runOnMainSync(()->require(list.isShown()&&list.getFirstVisiblePosition()==position.get(),"late response cannot reopen the book or reset the catalogue"));
    }
    private boolean catalogueAt(android.widget.ListView list,int position){
        java.util.concurrent.atomic.AtomicBoolean visible=new java.util.concurrent.atomic.AtomicBoolean();
        runOnMainSync(()->visible.set(list.isShown()&&list.getFirstVisiblePosition()==position));
        return visible.get();
    }
    private void reviewLanguage(Context context){
        String saved=AppLanguage.mode(context);
        try{
            AppLanguage.set(context,"en");
            require(AppLanguage.text(context,R.string.l10n_navigation_home).equals("Home"),"English native resources");
            require(AppLanguage.locale(context).equals("en"),"persisted locale");
            require(AppLanguage.text(context,R.string.l10n_android_player_chapter_progress,"current",2,"total",9).equals("Chapter 2 of 9"),"parameterized native translation");
            require(AudioService.displayError(context,"Impossible de lire ce fichier").equals("Unable to play this file"),"localized service error");
            require(AppLanguage.format("{title}","title","$5 {current}").equals("$5 {current}"),"user text is not reinterpreted");
            require(AppLanguage.text(context,R.string.l10n_android_settings_downloads).equals("Downloads"),"English downloads label");
            require(AppLanguage.text(context,R.string.l10n_android_player_no_audio).equals("No audio playing"),"English player state");
            runOnMainSync(()->{
                MobileUi ui=new MobileUi(context);
                android.widget.LinearLayout bar=ui.nav("Library",tab->{},false);
                require(contains(bar,"Home")&&contains(bar,"Library")&&contains(bar,"Settings"),"English shared navigation");
            });
            AppLanguage.set(context,"fr");
            require(AppLanguage.text(context,R.string.l10n_navigation_home).equals("Accueil"),"French native resources");
            require(AppLanguage.normalize("unsupported").equals("system"),"invalid mode fallback");
            require(AppLanguage.resolve("system",java.util.Locale.FRANCE).equals("fr"),"French system");
            require(AppLanguage.resolve("system",java.util.Locale.GERMANY).equals("en"),"English fallback");
        }finally{AppLanguage.set(context,saved);}
    }
    private void reviewPersonalizationMatrix(Context context){
        String oldLanguage=AppLanguage.mode(context),oldAppearance=AppAppearance.mode(context);
        try{
            runOnMainSync(()->{
                for(String language:new String[]{"fr","en","system"}){
                    AppLanguage.set(context,language);
                    String effective=AppLanguage.locale(context);
                    require(language.equals(AppLanguage.mode(context)),"saved language mode");
                    for(String mode:new String[]{"light","dark","system"}){
                        AppAppearance.set(context,mode);
                        require(mode.equals(AppAppearance.mode(context)),"saved appearance mode");
                        MobileUi ui=new MobileUi(context);
                        boolean light=AppAppearance.isLight(context);
                        require(ui.BG==(light?DesignTokens.LIGHT_CANVAS:DesignTokens.DARK_CANVAS),"matrix palette");
                        require(ui.INK==(light?DesignTokens.LIGHT_TEXT:DesignTokens.DARK_TEXT),"matrix foreground");
                        android.widget.LinearLayout nav=ui.nav("Library",tab->{},false);
                        require(contains(nav,"fr".equals(effective)?"Accueil":"Home"),"matrix home label");
                        require(contains(nav,"fr".equals(effective)?"Bibliothèque":"Library"),"matrix library label");
                    }
                }
                AppLanguage.set(context,"invalid");AppAppearance.set(context,"invalid");
                require(AppLanguage.mode(context).equals("system"),"invalid language recovery");
                require(AppAppearance.mode(context).equals("system"),"invalid appearance recovery");
            });
        }finally{AppLanguage.set(context,oldLanguage);AppAppearance.set(context,oldAppearance);}
    }
    private void reviewAppearance(Context context){
        require(AppAppearance.resolve("light",android.content.res.Configuration.UI_MODE_NIGHT_YES),"explicit light overrides dark system");
        require(!AppAppearance.resolve("dark",android.content.res.Configuration.UI_MODE_NIGHT_NO),"explicit dark overrides light system");
        require(!AppAppearance.resolve("system",android.content.res.Configuration.UI_MODE_NIGHT_YES),"system dark");
        require(AppAppearance.resolve("system",android.content.res.Configuration.UI_MODE_NIGHT_NO),"system light");
        require(AppAppearance.normalize("invalid").equals("system"),"invalid mode fallback");
        String saved=AppAppearance.mode(context);
        try{
            runOnMainSync(()->{
                AppAppearance.set(context,"light");
                MobileUi light=new MobileUi(context);
                require(light.BG==DesignTokens.LIGHT_CANVAS&&light.INK==DesignTokens.LIGHT_TEXT,"native light palette");
                require(AppAppearance.mode(context).equals("light"),"saved light choice");
                AppAppearance.set(context,"dark");
                MobileUi dark=new MobileUi(context);
                require(dark.BG==DesignTokens.DARK_CANVAS&&dark.INK==DesignTokens.DARK_TEXT,"native dark palette");
                require(light.BG==DesignTokens.LIGHT_CANVAS,"palette instances do not mutate");
            });
        }finally{AppAppearance.set(context,saved);}
    }
    @Override public void onStart(){
        Bundle result=new Bundle();Context c=getTargetContext();String savedMode=AppLanguage.mode(c);AppLanguage.set(c,"fr");AtomicReference<Intent> latest=new AtomicReference<>();
        java.util.List<String> offlinePlayback=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
            latest.set(i);
            if("124".equals(i.getStringExtra("book_id"))&&offlinePlayback.size()<25){
                offlinePlayback.add(i.getStringExtra("state")+" chapter "+i.getStringExtra("chapter_number")
                    +" at "+i.getIntExtra("position",0)+"/"+i.getIntExtra("duration",0)+" ms"
                    +" error="+i.getStringExtra("error"));
            }
        }};
        Activity activity=null;boolean registered=false;
        try{
            reviewAppearance(c);
            reviewLanguage(c);
            reviewPersonalizationMatrix(c);
            {byte[] pk=UpdateCheck.unhex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a"),sig=UpdateCheck.unhex("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b");require(UpdateCheck.verifyEd25519(pk,new byte[0],sig),"RFC8032 Ed25519 vector");require(!UpdateCheck.verifyEd25519(pk,new byte[]{1},sig),"reject modified manifest");}
            require(!UpdateProvider.name("../secret.apk")&&!UpdateProvider.name("x.apk"),"reject update path traversal");
            require(!UpdateCheck.mirror(new java.net.URL("https://release-assets.githubusercontent.com.evil.example/x")),"reject spoofed asset mirror");
            require(UpdateCheck.mirror(new java.net.URL("https://release-assets.githubusercontent.com/x")),"allow fixed release mirror");
            require(!UpdateCheck.sameSigners(null,null),"reject absent signing certificates");
            require(UpdateCheck.newer("v1.0.0","1.0.0-rc.33"),"stable newer than RC");
            require(UpdateCheck.newer("v1.10.0","1.9.9"),"numeric version ordering");
            require(!UpdateCheck.newer("v1.0.0","1.0.0")&&!UpdateCheck.newer("v0.9.0","1.0.0"),"no equal/downgrade");
            require(!UpdateCheck.newer("v2.0.0-rc.1","1.0.0"),"stable channel excludes RC");
            require(UpdateCheck.newer("v1.0.0-rc.34","1.0.0-rc.33",true),"beta RC progression");
            require(UpdateCheck.newer("v1.0.0-rc.10","1.0.0-rc.9",true),"numeric RC progression");
            require(!UpdateCheck.newer("v1.0.0-rc.34","1.0.0",true)&&!UpdateCheck.newer("v1.0.0-rc.33","1.0.0-rc.33",true),"no RC downgrade or equal version");
            org.json.JSONObject candidate=new org.json.JSONObject().put("draft",false).put("prerelease",true).put("tag_name","v1.0.0-rc.34");
            org.json.JSONObject older=new org.json.JSONObject().put("draft",false).put("prerelease",true).put("tag_name","v1.0.0-rc.9");
            org.json.JSONObject draft=new org.json.JSONObject().put("draft",true).put("prerelease",true).put("tag_name","v9.0.0-rc.1");
            require(UpdateCheck.release(candidate).isEmpty()&&UpdateCheck.release(candidate,true).equals("v1.0.0-rc.34")&&UpdateCheck.release(draft,true).isEmpty(),"strict beta eligibility");
            require(UpdateCheck.asset(candidate)==null,"beta must not enter stable installer");
            candidate.put("assets",new org.json.JSONArray().put(new org.json.JSONObject().put("name","Lisbook-android.apk").put("state","uploaded").put("size",1024).put("digest","sha256:"+new String(new char[64]).replace('\0','a')).put("browser_download_url",UpdateCheck.PAGE+"/download/v1.0.0-rc.34/Lisbook-android.apk")));
            UpdateCheck.Asset betaAsset=UpdateCheck.asset(candidate,true);require(betaAsset!=null&&UpdateCheck.asset(candidate)==null,"explicit beta asset selection only");
            org.json.JSONObject betaManifest=new org.json.JSONObject().put("schema",1).put("repository","YakeDev/Lisbook").put("version","1.0.0-rc.34").put("channel","beta").put("source_commit",new String(new char[40]).replace('\0','b')).put("assets",new org.json.JSONObject().put("Lisbook-android.apk",new org.json.JSONObject().put("sha256",betaAsset.digest).put("size",betaAsset.size)));
            require(UpdateCheck.manifestMatches(betaManifest,betaAsset),"beta manifest binds asset");
            betaManifest.put("channel","stable");require(!UpdateCheck.manifestMatches(betaManifest,betaAsset),"reject wrong channel manifest");
            require(UpdateCheck.select(new org.json.JSONArray().put(older).put(draft).put(candidate),true)==candidate,"select highest eligible beta independent of listing order");
            require(UpdateCheck.select(new org.json.JSONArray().put(candidate),false).length()==0,"stable list ignores beta");
            org.json.JSONObject manual=new org.json.JSONObject().put("draft",false).put("prerelease",true).put("tag_name","android-test-rc35").put("assets",candidate.getJSONArray("assets"));
            org.json.JSONArray withManual=new org.json.JSONArray().put(candidate).put(manual);
            require(UpdateCheck.select(withManual,true,true)==manual&&UpdateCheck.manualTestVersion(manual,true).equals("1.0.0-rc.35"),"show published Android test candidate in beta settings");
            require(UpdateCheck.select(withManual,true)==candidate&&UpdateCheck.asset(manual,true)==null,"manual test candidate cannot enter verified installation");
            require(UpdateCheck.select(withManual,false,true).length()==0,"stable settings exclude manual test candidate");
            require(UpdateCheck.manualTestVersion(new org.json.JSONObject(manual.toString()).put("draft",true),true).isEmpty()
                &&UpdateCheck.manualTestVersion(new org.json.JSONObject(manual.toString()).put("prerelease",false),true).isEmpty(),"manual candidate must be a published prerelease");
            org.json.JSONObject official=new org.json.JSONObject(candidate.toString()).put("tag_name","v1.0.0-rc.35");
            require(UpdateCheck.select(withManual.put(official),true,true)==official,"official beta wins at the same version");
            org.json.JSONObject versioned=new org.json.JSONObject(manual.toString()).put("tag_name","android-test-v1.0.0-rc.36");
            require(UpdateCheck.select(withManual.put(versioned),true,true)==versioned
                &&UpdateCheck.manualTestVersion(versioned,true).equals("1.0.0-rc.36"),"newer versioned Android prerelease wins discovery");
            require(UpdateCheck.select(withManual,true)==official&&UpdateCheck.asset(versioned,true)==null
                &&UpdateCheck.manualTestVersion(versioned,false).isEmpty(),"versioned Android test prerelease is beta display only");
            require(UpdateCheck.release(new org.json.JSONObject().put("draft",false).put("prerelease",false).put("tag_name","v1.0.0")).equals("v1.0.0"),"stable release parsing");
            require(UpdateCheck.release(new org.json.JSONObject().put("draft",true).put("prerelease",false).put("tag_name","v1.0.0")).isEmpty(),"reject draft");
            require("audio".equals(LibraryStore.kind("chapter.M4B","application/octet-stream")),"M4B classification");
            require("pdf".equals(LibraryStore.kind("notes.pdf","application/octet-stream")),"PDF classification");
            require(LibraryStore.kind("unsafe.exe","application/octet-stream")==null,"unsupported extension");
            require("https".equals(LibriVox.audioUrl("http://archive.org/download/test/a.mp3").getScheme()),"HTTPS upgrade");
            for(String invalid:new String[]{"https://archive.org.evil.example/a.mp3","https://archive.org:8443/a.mp3","https://archive.org/a.html","file:///secret.mp3"}){
                boolean rejected=false;try{LibriVox.audioUrl(invalid);}catch(Exception e){rejected=true;}require(rejected,"reject unsafe source");
            }
            require(!DownloadStore.valid("../secret"),"reject traversal");require(LinkedDocuments.find(c,"../secret")==null,"reject linked document traversal");require(DocumentStore.key(LinkedDocuments.key("content://test/ebook")),"opaque linked document key");require(LinkedDocuments.title("Book_(Z-Library).epub").equals("Book"),"clean display title");
            require(MobileUi.contentWidth(360)==360&&MobileUi.contentWidth(1400)==1280,"bounded tablet content");
            require(!MobileUi.expandedDockFor(599,600)&&MobileUi.expandedDockFor(640,450)&&!MobileUi.expandedDockFor(900,399)&&!MobileUi.expandedDockFor(600,900),"dock width breakpoint");
            require(!MobileUi.railFor(599,900)&&!MobileUi.railFor(600,900)&&!MobileUi.railFor(800,1200)&&MobileUi.railFor(1200,800)&&!MobileUi.railFor(900,399)&&MobileUi.railFor(900,400)&&MobileUi.contentLimit(800,1200)==720&&MobileUi.contentLimit(1200,800)==1280,"adaptive navigation by window dimensions");
            runOnMainSync(()->{MobileUi ui=new MobileUi(c);for(boolean side:new boolean[]{false,true}){android.widget.LinearLayout nav=ui.nav("Home",tab->{},side);int width=ui.dp(side?88:320),height=ui.dp(side?350:64);nav.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(height,android.view.View.MeasureSpec.EXACTLY));nav.layout(0,0,width,height);android.view.View settings=null;for(int n=0;n<nav.getChildCount();n++){android.view.View child=nav.getChildAt(n);if((side?"Paramètres":"Réglages").equals(child.getContentDescription()))settings=child;}require(settings!=null&&settings.isClickable()&&settings.getMeasuredHeight()>=ui.dp(48)&&settings.getBottom()<=height&&settings.getRight()<=width,"visible settings action in both layouts");}});
            require(MobileUi.railWidthFor(899)==88&&MobileUi.railWidthFor(900)==148&&MobileUi.railWidthFor(1100)==172&&MobileUi.contextPaneFor(640)&&!MobileUi.contextPaneFor(639),"desktop layout width rules");
            runOnMainSync(()->{MobileUi ui=new MobileUi(c);for(int width:new int[]{360,900}){android.widget.LinearLayout root=ui.column();android.widget.ScrollView scroll=new android.widget.ScrollView(c);root.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,0,1));android.widget.LinearLayout body=ui.column();android.view.View tall=new android.view.View(c);body.addView(tall,new android.widget.LinearLayout.LayoutParams(-1,ui.dp(1400)));ui.content(scroll,body);android.widget.LinearLayout header=ui.row();header.addView(ui.heading("Sticky header",18));header.setMinimumHeight(ui.dp(48));ui.pinHeader(scroll,header);int w=ui.dp(width),h=ui.dp(500);root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);int[] before=new int[2],after=new int[2];header.getLocationInWindow(before);scroll.scrollTo(0,ui.dp(300));header.getLocationInWindow(after);require(scroll.getScrollY()>0&&before[1]==after[1]&&scroll.getTop()>=header.getBottom(),"sticky toolbar outside scroll viewport");}});
            require(MobileUi.boundedWidth(620,920)==620&&MobileUi.boundedWidth(1400,920)==920,"actual viewport clamp");
            require(LibriVox.TRANSFER_CONNECT_MS==30000&&LibriVox.TRANSFER_READ_MS==90000,"slow transfer timeout budget");
            java.net.URI canonical=LibriVox.canonicalAudio("https://www.archive.org/download/test/a.mp3");require(canonical.getHost().equals("archive.org"),"canonical archive route");
            org.json.JSONObject routing=new org.json.JSONObject("{\"metadata\":{\"identifier\":\"test\"},\"files\":[{\"name\":\"a.mp3\"}],\"dir\":\"/1/items/test\",\"d2\":\"ia800001.us.archive.org\"}");
            require(LibriVox.alternateAudio(canonical,routing).getHost().equals("ia800001.us.archive.org"),"validated archive mirror");
            routing.put("d2","archive.org.evil.test");require(LibriVox.alternateAudio(canonical,routing).equals(canonical),"reject arbitrary mirror");
            require(LibriVox.downloadError(new LibriVox.TransferTimeout("réception des données audio",new java.net.SocketTimeoutException())).contains("réception des données audio"),"transfer phase diagnostic");
            runOnMainSync(()->{MobileUi ui=new MobileUi(c);android.widget.ScrollView s=new android.widget.ScrollView(c);android.widget.LinearLayout body=ui.column();ui.content(s,body);for(int width:new int[]{ui.dp(640),ui.dp(1200),ui.dp(600)}){s.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(ui.dp(500),android.view.View.MeasureSpec.EXACTLY));s.layout(0,0,s.getMeasuredWidth(),s.getMeasuredHeight());require(body.getMeasuredWidth()<=width,"portrait/landscape overflow");require(body.getMeasuredWidth()<=ui.dp(1280),"desktop content bound");require(body.getLeft()>=0,"negative content origin");}});
            require(LibriVox.downloadError(new LibriVox.HttpFailure(404)).contains("404")&&!LibriVox.retryable(new LibriVox.HttpFailure(404)),"missing source diagnostic");
            require(LibriVox.retryable(new java.net.SocketTimeoutException())&&LibriVox.retryable(new LibriVox.HttpFailure(503))&&!LibriVox.retryable(new LibriVox.StorageFailure("test")),"retry only transient failures");
            require(!EbookCatalog.filename("../x.pdf")&&!EbookCatalog.id("../x"),"ebook path validation");
            require(LibriVox.listedChapters(new LibriVox.Book(new org.json.JSONObject().put("id","123").put("title","Empty"))).isEmpty(),"exclude empty audio metadata");
            require(EbookArt.url("valid_item").equals("https://archive.org/services/img/valid_item")&&EbookArt.url("../x").isEmpty(),"ebook thumbnail URL");
            require(!EbookArt.cache(c,"valid_item").getParentFile().equals(new File(c.getCacheDir(),"book-art")),"separate image namespaces");
            org.json.JSONObject openItem=new org.json.JSONObject().put("metadata",new org.json.JSONObject().put("mediatype","texts").put("licenseurl","https://creativecommons.org/publicdomain/mark/1.0/")).put("files",new org.json.JSONArray().put(new org.json.JSONObject().put("name","sample.pdf").put("format","Text PDF").put("size",100)));
            require(EbookCatalog.choices(openItem).size()==1,"explicit public PDF");
            openItem.getJSONObject("metadata").put("access-restricted-item","true");require(EbookCatalog.choices(openItem).isEmpty(),"reject restricted ebook");
            openItem.getJSONObject("metadata").remove("access-restricted-item");openItem.getJSONObject("metadata").put("licenseurl","https://example.org/publicdomain/mark/1.0/");require(EbookCatalog.choices(openItem).isEmpty(),"reject unverified license");
            File badPdf=new File(c.getCacheDir(),"not-a-pdf");wav(badPdf);boolean invalidPdf=false;try{DocumentStore.validate(badPdf,"pdf");}catch(Exception e){invalidPdf=true;}require(invalidPdf,"reject invalid PDF signature");
            require("https".equals(CoverArt.allowed("http://librivox.org/cover.jpg").getScheme()),"artwork HTTPS upgrade");
            require(CoverArt.choose("https://librivox.org.evil.example/cover.jpg","https://archive.org/cover.jpg").equals("https://archive.org/cover.jpg"),"reject spoofed artwork host");
            require(CoverArt.choose("file:///secret","https://archive.org:8443/cover.jpg").isEmpty(),"reject unsafe artwork addresses");
            // Queue fixtures exercise numeric order, deduplication, restore and corrupt metadata.
            LibriVox.Book queueBook=new LibriVox.Book(new org.json.JSONObject().put("id","123").put("title","Offline regression book"));
            LibriVox.Chapter one=new LibriVox.Chapter(queueBook,new org.json.JSONObject().put("title","Chapter one").put("listen_url","https://archive.org/download/test/a.mp3"),0);
            LibriVox.Chapter two=new LibriVox.Chapter(queueBook,new org.json.JSONObject().put("title","Chapter two").put("listen_url","https://archive.org/download/test/b.mp3"),1);
            ChapterQueue.remember("123",java.util.Arrays.asList(two,one,two));ChapterQueue.activate(c,"123");
            require(ChapterQueue.forBook("123").size()==2&&ChapterQueue.following("123","1").equals("2")&&ChapterQueue.following("123","2").isEmpty(),"ordered deduplicated queue and terminal chapter");
            String stored=ChapterQueue.encode("123",ChapterQueue.forBook("123"));require(ChapterQueue.decode("123",stored).size()==2&&ChapterQueue.decode("456",stored).isEmpty(),"restore correct book only");
            require(ChapterQueue.decode("123",stored.replace("archive.org","archive.org.evil.example")).isEmpty(),"reject corrupt restored URLs");
            require(ChapterQueue.decode("123","{broken").isEmpty(),"reject malformed queue");
            ChapterQueue.clear();ChapterQueue.activate(c,"123");require(ChapterQueue.find("123","2")!=null,"restore queue after active clear");
            DownloadStore downloads=new DownloadStore(c);
            require("content".equals(downloads.uri("123","1").getScheme()),"private content URI");
            File fixture=downloads.folder("123","1");require(fixture.mkdirs()||fixture.isDirectory(),"download fixture directory");
            wav(downloads.audio("123","1"));
            try(FileOutputStream out=new FileOutputStream(new File(fixture,"metadata.json"))){out.write("{\"book\":\"123\",\"number\":\"1\",\"bookTitle\":\"Offline regression book\",\"title\":\"Chapter one\",\"author\":\"Test author\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            require(new DownloadStore(c).list().stream().anyMatch(o->"123".equals(o.optString("book"))),"saved chapter survives store recreation");
            ReadingState reading=new ReadingState(c);if(reading.favorite("book:123"))reading.toggle("book:123");require(reading.toggle("book:123"),"favorite added");require(new ReadingState(c).favorite("book:123"),"favorite persists");reading.collection("book:123","Classiques");require(new ReadingState(c).collection("book:123").equals("Classiques"),"collection persists");require(reading.collections().contains("Classiques"),"collection listed");reading.collection("book:123","");require(new ReadingState(c).collection("book:123").isEmpty(),"collection cleared");
            // Deterministic synthetic test data, only in instrumentation sandbox.
            java.util.List<LibriVox.Book> catalogue=new java.util.ArrayList<>();
            for(int n=123;n<=128;n++){String id=String.valueOf(n),title=n==123?"Offline regression book":"Fixture book "+n;File folder=downloads.folder(id,"1");require(folder.mkdirs()||folder.isDirectory(),"fixture folder");if(n!=123){wav(downloads.audio(id,"1"));try(FileOutputStream out=new FileOutputStream(new File(folder,"metadata.json"))){out.write(new org.json.JSONObject().put("book",id).put("number","1").put("bookTitle",title).put("title","Chapter one").put("author","Test author").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
                android.graphics.Bitmap art=android.graphics.Bitmap.createBitmap(300,400,android.graphics.Bitmap.Config.ARGB_8888);android.graphics.Canvas canvas=new android.graphics.Canvas(art);canvas.drawColor(new int[]{0xff174c43,0xff924a2e,0xff243d73,0xff584064,0xff51622e,0xff785b37}[n-123]);android.graphics.Paint paint=new android.graphics.Paint(3);paint.setColor(android.graphics.Color.WHITE);paint.setTextSize(28);paint.setTypeface(android.graphics.Typeface.SERIF);canvas.drawText("FIXTURE",36,80,paint);canvas.drawText("BOOK "+n,36,120,paint);try(FileOutputStream out=new FileOutputStream(new File(folder.getParentFile(),"cover.jpg"))){art.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out);}art.recycle();catalogue.add(new LibriVox.Book(new org.json.JSONObject().put("id",id).put("title",title)));}
            reading.catalogue(catalogue);reading.opened(downloads.uri("123","1"),"Offline regression book · Chapter one");c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).edit().putInt(downloads.uri("123","1").toString(),12000).putInt("duration:"+downloads.uri("123","1"),30000).apply();
            wav(new File(c.getCacheDir(),"smoke.wav"));
            IntentFilter filter=new IntentFilter(AudioService.STATE);
            if(Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null,Context.RECEIVER_NOT_EXPORTED);else c.registerReceiver(receiver,filter,AudioService.STATE_PERMISSION,null);registered=true;
            activity=startActivitySync(new Intent(c,MainActivity.class).putExtra("ui_test_no_network",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            visibleText(activity,"Accueil");visibleText(activity,"Ouvrir un audio");visibleText(activity,"À la une · Livre audio");visibleText(activity,"Explorer le catalogue");visibleText(activity,"Continuer l’écoute");visibleText(activity,"Découvrir des livres");require(hasSelectedTab(activity,"Accueil"),"Home tab is selected");reviewBottomNav(activity);Thread.sleep(500);capture(c,activity,"mobile-home");
            reviewReadingHub(c,activity);
            reviewVideoPlayback(c);
            Activity readerHost=activity;
            waitFor(()->hasWindowFocus(readerHost),"video Back restores source activity");
            Activity settings=startActivitySync(new Intent(c,SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            visibleText(settings,"Version installée");
            visibleText(settings,"Vérifier à l’ouverture des paramètres");
            runOnMainSync(()->{
                android.view.View root=settings.getWindow().getDecorView();
                java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
                root.findViewsWithText(matches,"Canal : Stable",android.view.View.FIND_VIEWS_WITH_TEXT);
                require(!matches.isEmpty()&&matches.get(0) instanceof android.widget.Button,"channel picker is a native button");
                android.view.View picker=matches.get(0);
                MobileUi ui=new MobileUi(settings);
                require(picker.isEnabled()&&picker.getHeight()>=ui.dp(48),"channel picker touch target");
                android.view.ViewParent parent=picker.getParent();
                while(parent!=null&&!(parent instanceof android.widget.ScrollView))parent=parent.getParent();
                require(parent instanceof android.widget.ScrollView,"updates remain scrollable");
                android.widget.ScrollView scroll=(android.widget.ScrollView)parent;
                android.graphics.Rect bounds=new android.graphics.Rect();
                picker.getDrawingRect(bounds);
                scroll.offsetDescendantRectToMyCoords(picker,bounds);
                scroll.scrollTo(0,Math.max(0,bounds.top-ui.dp(120)));
                android.graphics.Rect visible=new android.graphics.Rect();
                require(picker.getGlobalVisibleRect(visible)&&visible.height()==picker.getHeight(),"channel picker fully visible");
                matches.clear();
                root.findViewsWithText(matches,"Vérifier les mises à jour",android.view.View.FIND_VIEWS_WITH_TEXT);
                require(!matches.isEmpty()&&matches.get(0).getGlobalVisibleRect(visible)&&visible.height()==matches.get(0).getHeight(),"check button fully visible");
            });
            waitForIdleSync();
            capture(c,settings,"mobile-settings");
            runOnMainSync(settings::finish);
            waitForIdleSync();
            Activity lib=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("tab","Library").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            visibleText(lib,"Ma bibliothèque");require(hasSelectedTab(lib,"Bibliothèque"),"Library tab is selected");Thread.sleep(1200);visibleText(lib,"Offline regression book");visibleText(lib,"6 éléments");visibleText(lib,"Affichage grille");visibleText(lib,"Affichage liste");capture(c,lib,"mobile-library");runOnMainSync(lib::finish);waitForIdleSync();Thread.sleep(400);
            DiscoverActivity discover=(DiscoverActivity)startActivitySync(new Intent(c,DiscoverActivity.class).putExtra("ui_test_no_network",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            require(hasSelectedTab(discover,"Découvrir"),"Discover tab is selected");visibleText(discover,"Livres audio, ebooks et documents.");
            visibleText(discover,"Téléchargements");visibleText(discover,"Filtres");
            waitFor(()->hasText(discover,"Offline regression book"),"cached catalogue covers");
            capture(c,discover,"mobile-discover");
            reviewAudioDetails(c,discover,catalogue.get(0));
            ChapterQueue.remember("123",java.util.Arrays.asList(one,two));
            reviewCatalogueScroll(discover,catalogue);
            runOnMainSync(discover::finish);waitForIdleSync();Thread.sleep(400);
            reviewEbookSearch(c);
            reviewOfflineBook(c);
            Activity saved=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("offline",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(saved,"Offline regression book");runOnMainSync(saved::finish);waitForIdleSync();
            Activity fav=startActivitySync(new Intent(c,LibraryActivity.class).putExtra("favorites",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(fav,"Offline regression book");runOnMainSync(fav::finish);waitForIdleSync();
            reviewLibraryScroll(c,downloads);
            Uri source=Uri.parse("content://org.lisbook.mobile.fixture/sample.wav");
            c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).edit().remove(source.toString()).commit();
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(source).putExtra("title","Synthetic audio").putExtra("book_id","123")));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>0,"native WAV playback");
            Thread.sleep(400);capture(c,activity,"mobile-now-playing");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Paused".equals(latest.get().getStringExtra("state")),"pause");
            int paused=latest.get().getIntExtra("position",0);
            require(paused>0,"nonzero resume position");
            require(AudioService.validSpeed(1.25f)&&!AudioService.validSpeed(Float.NaN),"speed allowlist");
            Activity playerScreen=startActivitySync(new Intent(c,PlayerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();visibleText(playerScreen,"Lecture audio");visibleText(playerScreen,"Minuterie");runOnMainSync(()->{android.view.ViewGroup root=(android.view.ViewGroup)playerScreen.getWindow().getDecorView();java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();root.findViewsWithText(matches,"Commandes secondaires",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);require(!matches.isEmpty(),"secondary controls");android.view.ViewGroup row=(android.view.ViewGroup)matches.get(0);require(row.getChildCount()==4,"four secondary controls");int height=row.getChildAt(0).getMeasuredHeight();require(height>0,"nonzero control height");for(int k=1;k<4;k++)require(row.getChildAt(k).getMeasuredHeight()==height,"equal control heights");});Thread.sleep(350);capture(c,playerScreen,"mobile-full-player");runOnMainSync(playerScreen::finish);waitForIdleSync();
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.SPEED).putExtra("speed",1.25f)));
            waitFor(()->latest.get()!=null&&latest.get().getFloatExtra("speed",0)==1.25f&&"Paused".equals(latest.get().getStringExtra("state")),"speed change while paused");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",15)));
            waitFor(()->latest.get()!=null&&latest.get().getLongExtra("sleep_remaining",0)>0,"sleep timer armed");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TIMER).putExtra("minutes",0)));
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.TOGGLE)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state")),"resume");
            int seekTarget=12000;
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.SEEK).putExtra("position",seekTarget)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))
                &&latest.get().getIntExtra("position",0)>=seekTarget,"seek within a playing chapter");
            int beforeBackground=latest.get().getIntExtra("position",0);
            // Background the activity, verify progress continues with the foreground service.
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&latest.get().getIntExtra("position",0)>beforeBackground+1000,"background progress");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.STOP)));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"stop");
            // Reproduce the stop/state-query/reopen race without starting a service for STATE.
            latest.set(null);runOnMainSync(()->{for(int n=0;n<12;n++)AudioService.requestState(c);});
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"idle state query after stop");
            // Exercise actual service chapter selection and automatic transition using offline media.
            File second=downloads.folder("123","2");require(second.mkdirs()||second.isDirectory(),"second chapter directory");wav(downloads.audio("123","2"));
            try(FileOutputStream out=new FileOutputStream(new File(second,"metadata.json"))){out.write(two.json().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            Activity queueScreen=startActivitySync(new Intent(c,PlayerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            String cover="https://archive.org/services/img/lisbook-fixture";
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(downloads.uri("123","1")).putExtra("title","Offline regression book · Chapter one").putExtra("cover_url",cover)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&"1".equals(latest.get().getStringExtra("chapter_number")),"queue chapter one");
            require(cover.equals(latest.get().getStringExtra("cover_url")),"cover with older download metadata");
            waitFor(()->hasText(queueScreen,"Afficher les chapitres"),"chapter control");
            tapDescription(queueScreen,"Afficher les chapitres");
            waitFor(()->hasText(queueScreen,"En cours : Chapter one"),"current chapter identified in the list");
            waitFor(()->{AtomicReference<android.view.View> action=new AtomicReference<>();runOnMainSync(()->action.set(describedAction(queueScreen,"Retour au lecteur")));return action.get()!=null;},"visible chapter return action");
            capture(c,queueScreen,"mobile-audio-chapters");
            tapDescription(queueScreen,"Retour au lecteur");
            waitFor(()->{AtomicReference<android.view.View> action=new AtomicReference<>();runOnMainSync(()->action.set(describedAction(queueScreen,"Afficher les chapitres")));return action.get()!=null;},"chapter return restores player controls");
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.CHAPTER).putExtra("book_id","123").putExtra("chapter_number","2")));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&"2".equals(latest.get().getStringExtra("chapter_number")),"manual chapter two");
            // Use a short first chapter to exercise completion after manual navigation.
            wav(downloads.audio("123","1"),4);
            c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).edit().remove(downloads.uri("123","1").toString()).commit();
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.CHAPTER).putExtra("book_id","123").putExtra("chapter_number","1")));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))
                &&"1".equals(latest.get().getStringExtra("chapter_number"))&&latest.get().getIntExtra("duration",0)==4000,"manual previous chapter");
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&"2".equals(latest.get().getStringExtra("chapter_number")),"automatic next chapter");
            File otherSecond=downloads.folder("124","2");
            require(otherSecond.mkdirs()||otherSecond.isDirectory(),"offline-only second chapter directory");
            // Exercise natural completion independently of an asynchronous seek near EOF.
            wav(downloads.audio("124","1"),3);
            wav(downloads.audio("124","2"));
            try(FileOutputStream out=new FileOutputStream(new File(otherSecond,"metadata.json"))){
                out.write(new org.json.JSONObject().put("book","124").put("number","2").put("bookTitle","Fixture book 124").put("title","Chapter two").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            require(downloads.list().stream().anyMatch(item->"124".equals(item.optString("book"))&&"2".equals(item.optString("number"))),"the next downloaded chapter is present in the offline index");
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN)
                .setData(downloads.uri("124","1")).putExtra("title","Fixture book 124 · Chapter one").putExtra("offline_only",true)));
            waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&"124".equals(latest.get().getStringExtra("book_id"))&&"1".equals(latest.get().getStringExtra("chapter_number"))&&latest.get().getBooleanExtra("offline_only",false),"offline-only chapter one");
            try{
                waitFor(()->latest.get()!=null&&"Playing".equals(latest.get().getStringExtra("state"))&&"124".equals(latest.get().getStringExtra("book_id"))&&"2".equals(latest.get().getStringExtra("chapter_number"))&&latest.get().getBooleanExtra("offline_only",false),"offline-only automatic next chapter without a provider queue");
            }catch(AssertionError failure){throw new AssertionError(failure.getMessage()+"; states: "+offlinePlayback,failure);}
            runOnMainSync(()->c.startService(new Intent(c,AudioService.class).setAction(AudioService.STOP)));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"offline-only queue stop");
            downloads.remove("124","2");
            // Invalid foreground OPEN must still acknowledge Android's foreground contract.
            latest.set(null);
            runOnMainSync(()->c.startForegroundService(new Intent(c,AudioService.class).setAction(AudioService.OPEN).setData(Uri.parse("file:///invalid"))));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state")),"invalid foreground open stops cleanly");
            Thread.sleep(1500);latest.set(null);runOnMainSync(()->AudioService.requestState(c));
            waitFor(()->latest.get()!=null&&"Stopped".equals(latest.get().getStringExtra("state"))&&"Impossible d’ouvrir l’audio".equals(latest.get().getStringExtra("error")),"state query retains the playback error");
            runOnMainSync(queueScreen::finish);downloads.remove("123","2");c.getSharedPreferences("chapter-queue",Context.MODE_PRIVATE).edit().clear().apply();
            require(c.getSharedPreferences("audio-progress",Context.MODE_PRIVATE).getInt(source.toString(),0)>0,"persisted position");require(new ReadingState(c).recent().stream().anyMatch(o->source.toString().equals(o.optString("uri"))),"recent playback persists");for(int n=123;n<=128;n++)downloads.remove(String.valueOf(n),"1");
            result.putString("stream","PASS: classification, real WAV, pause/resume, background progress and persistence\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
        finally{AppLanguage.set(c,savedMode);c.stopService(new Intent(c,AudioService.class));if(registered)c.unregisterReceiver(receiver);if(activity!=null){Activity a=activity;runOnMainSync(a::finish);}}
    }
}
