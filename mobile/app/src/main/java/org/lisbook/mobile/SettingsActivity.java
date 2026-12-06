package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class SettingsActivity extends Activity {
    private MobileUi ui;private MobileUi.AuxiliaryAudio auxiliaryAudio; private boolean checking; private boolean beta; private String detectedTag=""; private TextView updateStatus; private Button channelButton,updateButton,installButton,cancelUpdate,releasesButton; private final java.util.concurrent.atomic.AtomicBoolean transferCancel=new java.util.concurrent.atomic.AtomicBoolean(); private boolean transferring; private java.io.File staged;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        LinearLayout root=ui.column();
        root.setBackgroundColor(MobileUi.BG);
        ui.mountShell(this,root);
        ui.systemInsets(root);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        auxiliaryAudio=ui.new AuxiliaryAudio(root);
        ui.auxiliaryNav(this,root,"Settings");
        LinearLayout body=ui.column();
        ui.pad(body,16,14,16,24);
        ui.content(scroll,body);

        LinearLayout header=ui.screenHeader("Paramètres");
        LinearLayout.LayoutParams back=new LinearLayout.LayoutParams(-2,-2);
        back.setMarginEnd(ui.dp(8));
        header.addView(ui.backAction("Retour à l’écran précédent",this::finish),0,back);
        ui.pinHeader(scroll,header);

        LinearLayout storage=section(body,"Bibliothèque et stockage",0);
        row(storage,"folder","Dossiers de la bibliothèque","Gérer les emplacements autorisés",()->
            startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true)));
        row(storage,"download","Téléchargements","Contenus enregistrés sur cet appareil",()->
            startActivity(new Intent(this,DownloadsActivity.class)));
        row(storage,"book","Lecteur numérique","Ouvrir un PDF ou EPUB",()->
            startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab","Read")));

        LinearLayout privacy=section(body,"Confidentialité",22);
        row(privacy,"trash","Historique local","Effacer les activités récentes",this::clearRecentHistory);
        addUpdateSettings(body);
        sectionHeading(body,"À propos",22);
        ui.add(body,ui.text("Lisbook · "+BuildConfig.VERSION_NAME+"\n"+BuildConfig.REVISION+" · "+BuildConfig.BUILT_AT,12,MobileUi.MUTED,false),10);
        ui.add(body,ui.text("Application locale. Les droits des œuvres dépendent de leur source et du pays d’utilisation.",12,MobileUi.MUTED,false),12);
    }
    private void sectionHeading(LinearLayout parent,String title,int margin){
        TextView heading=ui.heading(title,19);
        if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        ui.add(parent,heading,margin);
    }
    private LinearLayout section(LinearLayout parent,String title,int margin){
        sectionHeading(parent,title,margin);
        LinearLayout panel=ui.column();
        panel.setBackground(ui.shape(MobileUi.SURFACE,16,MobileUi.LINE));
        panel.setClipToOutline(true);
        ui.add(parent,panel,8);
        return panel;
    }
    private void clearRecentHistory(){
        new LisbookDialog.Builder(this).setTitle("Effacer l’historique récent ?")
            .setMessage("Vos livres, favoris et positions de lecture restent conservés.")
            .setNegativeButton("Annuler",null).setPositiveButton("Effacer",(d,w)->{
                getSharedPreferences("reading-state",MODE_PRIVATE).edit()
                    .remove("recent").remove("documents").remove(ReadingState.WEB_RESUME).apply();
                Toast.makeText(this,"Historique effacé",Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void addUpdateSettings(LinearLayout body){
        LinearLayout panel=section(body,"Mises à jour",22);
        ui.pad(panel,14,14,14,12);

        beta=getPreferences(MODE_PRIVATE).getBoolean("beta-channel",false);
        ui.add(panel,ui.text("Version installée",12,MobileUi.MUTED,false),0);
        ui.add(panel,ui.heading(BuildConfig.VERSION_NAME,21),4);
        channelButton=ui.button(channelText(),false,this::chooseChannel);
        channelButton.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        ui.add(panel,channelButton,12);

        updateStatus=ui.text("Vérifiez les versions disponibles sur GitHub.",14,MobileUi.INK,false);
        updateStatus.setBackground(ui.shape(MobileUi.BG,12,0));
        updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.pad(updateStatus,12,10,12,10);
        ui.add(panel,updateStatus,12);

        updateButton=ui.button("Vérifier les mises à jour",false,this::checkUpdates);
        addButtonIcon(updateButton,R.drawable.lucide_rotate_cw);
        ui.add(panel,updateButton,10);
        installButton=ui.button("Télécharger et installer",true,this::confirmUpdate);
        addButtonIcon(installButton,R.drawable.lucide_download);
        installButton.setVisibility(View.GONE);
        ui.add(panel,installButton,8);
        cancelUpdate=ui.button("Annuler le téléchargement",false,()->transferCancel.set(true));
        cancelUpdate.setVisibility(View.GONE);
        ui.add(panel,cancelUpdate,8);
        releasesButton=ui.button("Voir les versions sur GitHub",false,this::openReleases);
        addButtonIcon(releasesButton,R.drawable.lucide_chevron_right);
        ui.add(panel,releasesButton,8);

        Switch automatic=new Switch(this);
        automatic.setText("Vérifier à l’ouverture des paramètres");
        automatic.setTextColor(MobileUi.INK);
        automatic.setMinHeight(ui.dp(48));
        automatic.setSwitchPadding(ui.dp(12));
        int[][] checkedStates={{android.R.attr.state_checked},{}};
        automatic.setThumbTintList(new ColorStateList(checkedStates,new int[]{MobileUi.ACCENT,MobileUi.MUTED}));
        automatic.setTrackTintList(new ColorStateList(checkedStates,new int[]{MobileUi.SOFT,MobileUi.LINE}));
        automatic.setChecked(getPreferences(MODE_PRIVATE).getBoolean("check-updates",false));
        automatic.setOnCheckedChangeListener((v,on)->{
            getPreferences(MODE_PRIVATE).edit().putBoolean("check-updates",on).apply();
            if(on)checkUpdates();
        });
        ui.add(panel,automatic,6);
        if(automatic.isChecked())checkUpdates();
    }
    private void addButtonIcon(Button button,int resource){
        Drawable icon=getDrawable(resource).mutate();
        icon.setBounds(0,0,ui.dp(18),ui.dp(18));
        icon.setTintList(button.getTextColors());
        button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        button.setCompoundDrawablesRelative(icon,null,null,null);
        button.setCompoundDrawablePadding(ui.dp(8));
    }
    private void openReleases(){try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(detectedTag.isEmpty()?UpdateCheck.PAGE:UpdateCheck.PAGE+"/tag/"+detectedTag)));}catch(Exception e){updateStatus.setText("Navigateur indisponible.");}}
    private String channelText(){return "Canal : "+(beta?"Bêta":"Stable")+"  ▾";}
    private void showDetectedRelease(String tag){
        detectedTag=tag;
        releasesButton.setText(tag.isEmpty()?"Voir les versions sur GitHub":"Ouvrir cette version sur GitHub");
    }
    private void chooseChannel(){
        if(checking||transferring)return;
        new LisbookDialog.Builder(this).setTitle("Canal de mise à jour").setItems(new String[]{"Stable — Versions officielles","Bêta — Versions de test et stables"},(d,n)->{
            if(n==1&&!beta){new LisbookDialog.Builder(this).setTitle("Activer le canal Bêta ?").setMessage("Les versions de test peuvent présenter des anomalies. Aucune installation automatique ni contournement des signatures.").setNegativeButton("Annuler",null).setPositiveButton("Activer",(dialog,w)->setChannel(true)).show();}
            else setChannel(n==1);
        }).setNegativeButton("Fermer",null).show();
    }
    private void setChannel(boolean value){
        if(checking||transferring)return;beta=value;getPreferences(MODE_PRIVATE).edit().putBoolean("beta-channel",beta).apply();channelButton.setText(channelText());checkUpdates();
    }
    private void checkUpdates(){
        if(checking||transferring)return;checking=true;updateButton.setEnabled(false);channelButton.setEnabled(false);installButton.setVisibility(View.GONE);showDetectedRelease("");
        final boolean selectedBeta=beta;updateStatus.setText(selectedBeta?"Recherche de versions bêta et stables…":"Recherche d’une version stable…");
        new Thread(()->{String message;String found="";boolean available=false;
            try{
                org.json.JSONObject metadata=UpdateCheck.metadata(selectedBeta,true);String tag=UpdateCheck.release(metadata,selectedBeta);
                String manualVersion=UpdateCheck.manualTestVersion(metadata,selectedBeta);
                if(!manualVersion.isEmpty()){
                    found=metadata.optString("tag_name");
                    message="Préversion de test "+manualVersion+" publiée sur GitHub. ";
                    if(manualVersion.equals(BuildConfig.VERSION_NAME))message+="Cette version est déjà installée.";
                    else if(UpdateCheck.newer("v"+manualVersion,BuildConfig.VERSION_NAME,true))message+="Installation manuelle depuis GitHub.";
                    else message+="Votre version installée est plus récente.";
                }
                else if(tag.isEmpty())message=selectedBeta?"Aucune version bêta ou stable publiée.":"Aucune release stable disponible.";
                else if(!UpdateCheck.newer(tag,BuildConfig.VERSION_NAME,selectedBeta))message="Vous disposez déjà de cette version ou d’une version plus récente.";
                else {found=tag;available=UpdateCheck.asset(metadata,selectedBeta)!=null&&UpdateCheck.supportsVerifiedUpdates();
                    message="Nouvelle version : "+tag+(available?". Installation vérifiée disponible.":metadata.optBoolean("prerelease")?". Version de test : installation vérifiée indisponible. Consultez GitHub.":". Installation intégrée indisponible. Consultez GitHub.");}
            }catch(Exception e){message="Vérification indisponible. Réessayez avec une connexion Internet.";}
            final String result=message,releaseTag=found;final boolean canInstall=available;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;checking=false;updateButton.setEnabled(true);channelButton.setEnabled(true);showDetectedRelease(releaseTag);installButton.setVisibility(canInstall?View.VISIBLE:View.GONE);updateStatus.setText(result);});
        },"lisbook-update-check").start();
    }
    private void confirmUpdate(){
        if(transferring||checking||detectedTag.isEmpty()||!UpdateCheck.newer(detectedTag,BuildConfig.VERSION_NAME,beta))return;
        final boolean selectedBeta=beta;final String confirmedTag=detectedTag;
        new LisbookDialog.Builder(this).setTitle("Installer "+confirmedTag+" ?").setMessage((confirmedTag.contains("-rc.")?"Cette version Bêta peut présenter des anomalies. Sauvegardez vos données. ":"")+"Le fichier sera vérifié avant ouverture de l’installateur Android. Une signature différente sera refusée.").setNegativeButton("Annuler",null).setPositiveButton("Continuer",(d,w)->{
            if(!getPackageManager().canRequestPackageInstalls()){try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())));updateStatus.setText("Autorisez l’installation pour Lisbook, puis revenez et relancez.");}catch(Exception e){updateStatus.setText("Autorisation indisponible.");}return;}
            transferring=true;channelButton.setEnabled(false);transferCancel.set(false);updateButton.setEnabled(false);installButton.setEnabled(false);cancelUpdate.setVisibility(View.VISIBLE);updateStatus.setText("Téléchargement et vérification…");
            updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
            new Thread(()->{java.io.File file=null;String error=null;try{final long[] last={0};file=UpdateCheck.stage(this,selectedBeta,confirmedTag,transferCancel,bytes->{long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]>500){last[0]=now;runOnUiThread(()->{if(!isDestroyed())updateStatus.setText("Téléchargement : "+(bytes/1048576)+" Mio");});}});}catch(Exception e){error=transferCancel.get()?"Téléchargement annulé.":"Mise à jour refusée ou indisponible : "+e.getMessage();}
                final java.io.File result=file;final String message=error;runOnUiThread(()->{if(isFinishing()||isDestroyed()){if(result!=null)result.delete();return;}transferring=false;channelButton.setEnabled(true);updateButton.setEnabled(true);installButton.setEnabled(true);cancelUpdate.setVisibility(View.GONE);
                    updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                    if(result==null){updateStatus.setText(message);return;}if(staged!=null)staged.delete();staged=result;updateStatus.setText("Empreinte et identité vérifiées. Confirmez dans Android.");
                    try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.uri(result),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){updateStatus.setText("Installateur Android indisponible.");}
                });},"lisbook-update-download").start();
        }).show();
    }
    @Override protected void onDestroy(){transferCancel.set(true);super.onDestroy();}
    private void row(LinearLayout parent,String icon,String title,String detail,Runnable action){
        if(parent.getChildCount()>0){
            View divider=new View(this);
            divider.setBackgroundColor(MobileUi.LINE);
            LinearLayout.LayoutParams dividerParams=new LinearLayout.LayoutParams(-1,ui.dp(1));
            dividerParams.setMarginStart(ui.dp(60));
            parent.addView(divider,dividerParams);
        }
        LinearLayout row=ui.row();
        ui.pad(row,12,10,12,10);
        row.setMinimumHeight(ui.dp(56));
        row.setBackground(ui.ripple(Color.TRANSPARENT,0,0));
        row.addView(ui.tileIcon(icon,MobileUi.ACCENT,36));
        LinearLayout labels=ui.column();
        ui.pad(labels,12,0,8,0);
        labels.addView(ui.heading(title,15));
        ui.add(labels,ui.text(detail,12,MobileUi.MUTED,false),4);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if(!"trash".equals(icon))row.addView(ui.icon("chevron",MobileUi.MUTED,20));
        row.setContentDescription(title+". "+detail);
        row.setFocusable(true);
        row.setOnClickListener(v->action.run());
        ui.add(parent,row,0);
    }
    @Override protected void onStart(){super.onStart();auxiliaryAudio.start();}
    @Override protected void onStop(){auxiliaryAudio.stop();super.onStop();}

}
