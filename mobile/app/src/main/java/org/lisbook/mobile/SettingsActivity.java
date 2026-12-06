package org.lisbook.mobile;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class SettingsActivity extends AppearanceActivity {
    private MobileUi ui;private MobileUi.AuxiliaryAudio auxiliaryAudio; private boolean checking; private boolean beta; private String detectedTag=""; private TextView updateStatus; private Button channelButton,updateButton,installButton,cancelUpdate,releasesButton; private final java.util.concurrent.atomic.AtomicBoolean transferCancel=new java.util.concurrent.atomic.AtomicBoolean(); private boolean transferring; private java.io.File staged;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ui=new MobileUi(this);
        LinearLayout root=ui.mountPage(this);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        auxiliaryAudio=ui.new AuxiliaryAudio(root);
        ui.auxiliaryNav(this,root,"Settings");
        LinearLayout body=ui.column();
        ui.contentInsets(body,MobileUi.SPACE_3,MobileUi.SPACE_5);
        ui.content(scroll,body);

        LinearLayout header=ui.screenHeader(tr(R.string.l10n_navigation_settings));
        LinearLayout.LayoutParams back=new LinearLayout.LayoutParams(-2,-2);
        back.setMarginEnd(ui.dp(8));
        header.addView(ui.plainBackAction(tr(R.string.l10n_web_reader_back_previous),this::finish),0,back);
        ui.pinHeader(scroll,header);

        LinearLayout appearance=section(body,tr(R.string.l10n_settings_personalization),0);
        row(appearance,"settings",tr(R.string.l10n_settings_appearance),AppAppearance.label(this,AppAppearance.mode(this)),this::chooseAppearance);
        row(appearance,"settings",tr(R.string.l10n_settings_language),AppLanguage.label(this,AppLanguage.mode(this)),this::chooseLanguage);
        LinearLayout storage=section(body,tr(R.string.l10n_android_settings_storage),MobileUi.SPACE_5);
        row(storage,"folder",tr(R.string.l10n_android_settings_folders),tr(R.string.l10n_android_settings_authorized),()->
            startActivity(new Intent(this,LibraryActivity.class).putExtra("storage",true)));
        row(storage,"download",tr(R.string.l10n_android_settings_downloads),tr(R.string.l10n_android_settings_saved_device),()->
            startActivity(new Intent(this,DownloadsActivity.class)));
        row(storage,"book",tr(R.string.l10n_android_settings_digital_reader),tr(R.string.l10n_android_settings_open_document),()->
            startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab","Read")));

        LinearLayout privacy=section(body,tr(R.string.l10n_android_settings_privacy),MobileUi.SPACE_5);
        row(privacy,"trash",tr(R.string.l10n_android_settings_local_history),tr(R.string.l10n_android_settings_clear_recent),this::clearRecentHistory);
        addUpdateSettings(body);
        ui.add(body,ui.sectionTitle(tr(R.string.l10n_android_settings_about)),MobileUi.SPACE_5);
        ui.add(body,ui.text("Lisbook · "+BuildConfig.VERSION_NAME+"\n"+BuildConfig.REVISION+" · "+BuildConfig.BUILT_AT,12,ui.MUTED,false),MobileUi.SPACE_2);
        ui.add(body,ui.text(tr(R.string.l10n_android_settings_rights),12,ui.MUTED,false),MobileUi.SPACE_3);
    }
    private String tr(int id,Object... args){return AppLanguage.text(this,id,args);}
    private void chooseLanguage(){
        if(transferring||checking)return;
        String[] modes={"system","fr","en"};
        String current=AppLanguage.mode(this);
        String[] labels=new String[modes.length];
        for(int i=0;i<modes.length;i++)labels[i]=AppLanguage.label(this,modes[i])+(modes[i].equals(current)?"  ✓":"");
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_settings_language)).setMessage(tr(R.string.l10n_settings_language_reader_notice)).setItems(labels,(d,n)->{
            if(!modes[n].equals(current)){AppLanguage.set(this,modes[n]);AudioService.refreshLanguage();recreate();}
        }).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private void chooseAppearance(){
        if(transferring||checking)return;
        final String[] modes={AppAppearance.SYSTEM,AppAppearance.LIGHT,AppAppearance.DARK};
        String current=AppAppearance.mode(this);
        String[] labels=new String[modes.length];
        for(int i=0;i<modes.length;i++)labels[i]=AppAppearance.label(this,modes[i])+(modes[i].equals(current)?"  ✓":"");
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_settings_appearance)).setItems(labels,(d,n)->{
            if(!modes[n].equals(current)){AppAppearance.set(this,modes[n]);recreate();}
        }).setNegativeButton(tr(R.string.l10n_common_cancel),null).show();
    }
    private LinearLayout section(LinearLayout parent,String title,int margin){
        ui.add(parent,ui.sectionTitle(title),margin);
        LinearLayout panel=ui.panel();
        ui.add(parent,panel,MobileUi.SPACE_2);
        return panel;
    }
    private void clearRecentHistory(){
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_settings_clear_history_title))
            .setMessage(tr(R.string.l10n_android_settings_clear_history_message))
            .setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_android_settings_clear),(d,w)->{
                getSharedPreferences("reading-state",MODE_PRIVATE).edit()
                    .remove("recent").remove("documents").remove(ReadingState.WEB_RESUME).apply();
                Toast.makeText(this,tr(R.string.l10n_android_settings_history_cleared),Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void addUpdateSettings(LinearLayout body){
        LinearLayout panel=section(body,tr(R.string.l10n_web_copy_updates),MobileUi.SPACE_5);
        ui.pad(panel,MobileUi.SPACE_4,MobileUi.SPACE_4,MobileUi.SPACE_4,MobileUi.SPACE_3);

        beta=getPreferences(MODE_PRIVATE).getBoolean("beta-channel",false);
        ui.add(panel,ui.text(tr(R.string.l10n_android_settings_installed_version),12,ui.MUTED,false),0);
        ui.add(panel,ui.heading(BuildConfig.VERSION_NAME,21),4);
        channelButton=ui.iconLabelButton(channelText(),R.drawable.lucide_settings,false,this::chooseChannel);
        ui.add(panel,channelButton,MobileUi.SPACE_3);

        updateStatus=ui.statusText(tr(R.string.l10n_android_settings_check_prompt));
        updateStatus.setBackground(ui.shape(ui.BG,MobileUi.CONTROL_RADIUS,0));
        ui.pad(updateStatus,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3,MobileUi.SPACE_3);
        ui.add(panel,updateStatus,MobileUi.SPACE_3);

        updateButton=ui.iconLabelButton(tr(R.string.l10n_web_copy_check_updates),R.drawable.lucide_rotate_cw,false,this::checkUpdates);
        ui.add(panel,updateButton,MobileUi.SPACE_2);
        installButton=ui.iconLabelButton(tr(R.string.l10n_web_copy_install_update),R.drawable.lucide_download,true,this::confirmUpdate);
        installButton.setVisibility(View.GONE);
        ui.add(panel,installButton,8);
        cancelUpdate=ui.button(tr(R.string.l10n_web_copy_cancel_download),false,()->transferCancel.set(true));
        cancelUpdate.setVisibility(View.GONE);
        ui.add(panel,cancelUpdate,8);
        releasesButton=ui.iconLabelButton(tr(R.string.l10n_android_settings_view_releases),R.drawable.lucide_chevron_right,false,this::openReleases);
        ui.add(panel,releasesButton,8);

        Switch automatic=new Switch(this);
        automatic.setText(tr(R.string.l10n_web_copy_auto_check));
        automatic.setTextColor(ui.INK);
        automatic.setMinHeight(ui.dp(MobileUi.TARGET));
        automatic.setSwitchPadding(ui.dp(12));
        int[][] checkedStates={{android.R.attr.state_checked},{}};
        automatic.setThumbTintList(new ColorStateList(checkedStates,new int[]{ui.ACCENT,ui.MUTED}));
        automatic.setTrackTintList(new ColorStateList(checkedStates,new int[]{ui.SOFT,ui.LINE}));
        automatic.setChecked(getPreferences(MODE_PRIVATE).getBoolean("check-updates",false));
        automatic.setOnCheckedChangeListener((v,on)->{
            getPreferences(MODE_PRIVATE).edit().putBoolean("check-updates",on).apply();
            if(on)checkUpdates();
        });
        ui.add(panel,automatic,6);
        if(automatic.isChecked())checkUpdates();
    }
    private void openReleases(){try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(detectedTag.isEmpty()?UpdateCheck.PAGE:UpdateCheck.PAGE+"/tag/"+detectedTag)));}catch(Exception e){updateStatus.setText(tr(R.string.l10n_android_settings_browser_unavailable));}}
    private String channelText(){return "Canal : "+(beta?tr(R.string.l10n_web_updates_beta):tr(R.string.l10n_web_copy_stable))+"  ▾";}
    private void showDetectedRelease(String tag){
        detectedTag=tag;
        releasesButton.setText(tag.isEmpty()?tr(R.string.l10n_android_settings_view_releases):tr(R.string.l10n_android_settings_open_release));
    }
    private void chooseChannel(){
        if(checking||transferring)return;
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_copy_update_channel)).setItems(new String[]{tr(R.string.l10n_android_settings_stable_channel),tr(R.string.l10n_android_settings_beta_channel)},(d,n)->{
            if(n==1&&!beta){new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_android_settings_enable_beta)).setMessage(tr(R.string.l10n_android_settings_beta_warning)).setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_android_settings_activate),(dialog,w)->setChannel(true)).show();}
            else setChannel(n==1);
        }).setNegativeButton(tr(R.string.l10n_common_close),null).show();
    }
    private void setChannel(boolean value){
        if(checking||transferring)return;beta=value;getPreferences(MODE_PRIVATE).edit().putBoolean("beta-channel",beta).apply();channelButton.setText(channelText());checkUpdates();
    }
    private void checkUpdates(){
        if(checking||transferring)return;checking=true;updateButton.setEnabled(false);channelButton.setEnabled(false);installButton.setVisibility(View.GONE);showDetectedRelease("");
        final boolean selectedBeta=beta;updateStatus.setText(selectedBeta?tr(R.string.l10n_web_updates_checking_beta):tr(R.string.l10n_web_updates_checking_stable));
        new Thread(()->{String message;String found="";boolean available=false;
            try{
                org.json.JSONObject metadata=UpdateCheck.metadata(selectedBeta,true);String tag=UpdateCheck.release(metadata,selectedBeta);
                String manualVersion=UpdateCheck.manualTestVersion(metadata,selectedBeta);
                if(!manualVersion.isEmpty()){
                    found=metadata.optString("tag_name");
                    message="Préversion de test "+manualVersion+" publiée sur GitHub. ";
                    if(manualVersion.equals(BuildConfig.VERSION_NAME))message+=tr(R.string.l10n_android_settings_installed);
                    else if(UpdateCheck.newer("v"+manualVersion,BuildConfig.VERSION_NAME,true))message+=tr(R.string.l10n_android_settings_manual_install);
                    else message+=tr(R.string.l10n_android_settings_newer_installed);
                }
                else if(tag.isEmpty())message=selectedBeta?tr(R.string.l10n_web_updates_no_beta):tr(R.string.l10n_web_updates_no_stable);
                else if(!UpdateCheck.newer(tag,BuildConfig.VERSION_NAME,selectedBeta))message=tr(R.string.l10n_web_updates_up_to_date);
                else {found=tag;available=UpdateCheck.asset(metadata,selectedBeta)!=null&&UpdateCheck.supportsVerifiedUpdates();
                    message="Nouvelle version : "+tag+(available?". Installation vérifiée disponible.":metadata.optBoolean("prerelease")?". Version de test : installation vérifiée indisponible. Consultez GitHub.":". Installation intégrée indisponible. Consultez GitHub.");}
            }catch(Exception e){message=tr(R.string.l10n_android_settings_check_failed);}
            final String result=message,releaseTag=found;final boolean canInstall=available;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;checking=false;updateButton.setEnabled(true);channelButton.setEnabled(true);showDetectedRelease(releaseTag);installButton.setVisibility(canInstall?View.VISIBLE:View.GONE);updateStatus.setText(result);});
        },"lisbook-update-check").start();
    }
    private void confirmUpdate(){
        if(transferring||checking||detectedTag.isEmpty()||!UpdateCheck.newer(detectedTag,BuildConfig.VERSION_NAME,beta))return;
        final boolean selectedBeta=beta;final String confirmedTag=detectedTag;
        new LisbookDialog.Builder(this).setTitle(tr(R.string.l10n_web_updates_install_version,"version",confirmedTag)).setMessage((confirmedTag.contains("-rc.")?"Cette version Bêta peut présenter des anomalies. Sauvegardez vos données. ":"")+tr(R.string.l10n_android_settings_verify_file)).setNegativeButton(tr(R.string.l10n_common_cancel),null).setPositiveButton(tr(R.string.l10n_web_updates_continue),(d,w)->{
            if(!getPackageManager().canRequestPackageInstalls()){try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())));updateStatus.setText(tr(R.string.l10n_android_settings_allow_install));}catch(Exception e){updateStatus.setText(tr(R.string.l10n_android_settings_permission_unavailable));}return;}
            transferring=true;channelButton.setEnabled(false);transferCancel.set(false);updateButton.setEnabled(false);installButton.setEnabled(false);cancelUpdate.setVisibility(View.VISIBLE);updateStatus.setText(tr(R.string.l10n_android_settings_verifying));
            updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
            new Thread(()->{java.io.File file=null;String error=null;try{final long[] last={0};file=UpdateCheck.stage(this,selectedBeta,confirmedTag,transferCancel,bytes->{long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]>500){last[0]=now;runOnUiThread(()->{if(!isDestroyed())updateStatus.setText(tr(R.string.l10n_android_settings_download_progress,"size",bytes/1048576));});}});}catch(Exception e){error=transferCancel.get()?tr(R.string.l10n_android_settings_cancelled):tr(R.string.l10n_android_settings_update_error,"error",e.getMessage());}
                final java.io.File result=file;final String message=error;runOnUiThread(()->{if(isFinishing()||isDestroyed()){if(result!=null)result.delete();return;}transferring=false;channelButton.setEnabled(true);updateButton.setEnabled(true);installButton.setEnabled(true);cancelUpdate.setVisibility(View.GONE);
                    updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                    if(result==null){updateStatus.setText(message);return;}if(staged!=null)staged.delete();staged=result;updateStatus.setText(tr(R.string.l10n_android_settings_verified));
                    try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.uri(result),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){updateStatus.setText(tr(R.string.l10n_android_settings_installer_unavailable));}
                });},"lisbook-update-download").start();
        }).show();
    }
    @Override protected void onDestroy(){transferCancel.set(true);super.onDestroy();}
    private void row(LinearLayout parent,String icon,String title,String detail,Runnable action){
        if(parent.getChildCount()>0){
            View divider=ui.divider();
            ((LinearLayout.LayoutParams)divider.getLayoutParams()).setMarginStart(ui.dp(46));
            parent.addView(divider);
        }
        ui.add(parent,ui.actionRow(icon,title,detail,action),0);
    }
    @Override protected void onStart(){super.onStart();auxiliaryAudio.start();}
    @Override protected void onStop(){auxiliaryAudio.stop();super.onStop();}

}
