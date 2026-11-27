package com.flacflow.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int BG=0xff101613, PANEL=0xff1d2822, INK=0xfff0f7f2, MUTED=0xffa1b3a8, GREEN=0xff71e5ae;
    private final ExecutorService network=Executors.newFixedThreadPool(3);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout results;
    private TextView status, now, clock, downloadStatus;
    private EditText query;
    private SeekBar seek;
    private Button toggle, searchTab, libraryTab;
    private MediaPlayer player;
    private boolean ready=false, browsing=true, dragging=false, foreground=false;
    private int screenToken=0, playToken=0;
    private File library, exportFile;
    private String currentTitle="";
    private final Set<String> activeDownloads=new HashSet<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        library=new File(getFilesDir(),"lossless");
        if(!library.exists()) library.mkdirs();
        buildUi(); showSearch(); ui.post(ticker);
    }
    private int dp(float v){ return (int)(getResources().getDisplayMetrics().density*v+0.5f); }
    private LinearLayout column(){ LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row(){ LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private GradientDrawable bg(int color,int radius){ GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g; }
    private TextView text(String s,int size,int color){ TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    private TextView heading(String s,int size){ TextView t=text(s,size,INK); t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t; }
    private Button button(String s,boolean primary,Runnable action){ Button b=new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(13); b.setTextColor(primary?BG:GREEN); b.setBackground(bg(primary?GREEN:0xff28372e,12)); b.setPadding(dp(12),0,dp(12),0); b.setMinHeight(dp(44)); b.setMinimumHeight(dp(44)); b.setOnClickListener(v->action.run()); return b; }
    private void gap(LinearLayout l,int h){ l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h))); }
    private void weight(LinearLayout l,View v){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1); p.setMargins(dp(3),0,dp(3),0); l.addView(v,p); }
    private void buildUi(){
        LinearLayout root=column(); root.setBackgroundColor(BG); root.setPadding(dp(16),dp(10),dp(16),dp(10));
        setContentView(root);
        root.addView(heading("FlacFlow",30));
        root.addView(text("LOSSLESS AUDIO  /  NO RE-ENCODING",11,GREEN)); gap(root,14);
        LinearLayout tabs=row(); searchTab=button("Discover",true,this::showSearch); libraryTab=button("Downloads",false,this::showLibrary); weight(tabs,searchTab); weight(tabs,libraryTab); root.addView(tabs); gap(root,10);
        LinearLayout searchRow=row(); query=new EditText(this); query.setSingleLine(); query.setTextColor(INK); query.setHintTextColor(MUTED); query.setHint("Song, artist, or album"); query.setTextSize(15); query.setPadding(dp(12),0,dp(12),0); query.setBackground(bg(PANEL,12)); query.setInputType(InputType.TYPE_CLASS_TEXT); query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); searchRow.addView(query,new LinearLayout.LayoutParams(0,dp(48),1));
        Button go=button("Search",true,this::search); LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(85),dp(48)); gp.leftMargin=dp(8); searchRow.addView(go,gp); root.addView(searchRow); query.setOnEditorActionListener((v,a,e)->{search();return true;}); gap(root,6);
        root.addView(button("Open a direct FLAC link",false,this::directDialog),new LinearLayout.LayoutParams(-1,dp(44))); gap(root,10);
        status=text("",13,MUTED); root.addView(status); gap(root,7);
        ScrollView sc=new ScrollView(this); sc.setFillViewport(false); results=column(); sc.addView(results); root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        downloadStatus=text("",12,GREEN); downloadStatus.setVisibility(View.GONE); root.addView(downloadStatus);
        gap(root,8); LinearLayout card=column(); card.setPadding(dp(14),dp(12),dp(14),dp(12)); card.setBackground(bg(PANEL,16));
        card.addView(text("NOW PLAYING",11,GREEN)); now=heading("Choose a FLAC track",17); now.setMaxLines(2); card.addView(now); seek=new SeekBar(this); seek.setMax(1000); seek.setEnabled(false); card.addView(seek); clock=text("0:00 / 0:00",12,MUTED); card.addView(clock);
        LinearLayout controls=row(); toggle=button("Play",true,this::togglePlay); weight(controls,toggle); weight(controls,button("Stop",false,this::stopPlayback)); card.addView(controls); root.addView(card);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){ public void onProgressChanged(SeekBar b,int p,boolean user){} public void onStartTrackingTouch(SeekBar b){dragging=true;} public void onStopTrackingTouch(SeekBar b){dragging=false; if(ready&&player!=null)try{player.seekTo((int)((long)player.getDuration()*b.getProgress()/1000));}catch(Exception ignored){} } });
    }
    private void tabColors(){ searchTab.setTextColor(browsing?BG:GREEN); searchTab.setBackground(bg(browsing?GREEN:0xff28372e,12)); libraryTab.setTextColor(!browsing?BG:GREEN); libraryTab.setBackground(bg(!browsing?GREEN:0xff28372e,12)); }
    private void showSearch(){ browsing=true; tabColors(); screenToken++; results.removeAllViews(); status.setText("Discover openly licensed FLAC recordings from Internet Archive."); addNote("Search an artist or title, then open a release to see available FLAC tracks. Catalog availability and licensing vary. You can also use a direct HTTPS FLAC link you have permission to access."); }
    private void addNote(String s){ TextView t=text(s,15,MUTED); t.setPadding(dp(8),dp(12),dp(8),dp(12)); results.addView(t); }
    private LinearLayout card(String title,String subtitle){ LinearLayout c=column(); c.setPadding(dp(12),dp(11),dp(12),dp(11)); c.setBackground(bg(PANEL,14)); c.addView(heading(title,16)); TextView t=text(subtitle,12,MUTED); t.setTextIsSelectable(true); c.addView(t); gap(c,9); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(8); results.addView(c,p); return c; }
    private void search(){
        String s=query.getText().toString().trim(); if(s.isEmpty()){toast("Enter a song, artist, or album");return;}
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(query.getWindowToken(),0); query.clearFocus();
        browsing=true;tabColors(); int token=++screenToken; results.removeAllViews(); status.setText("Searching licensed releases...");
        network.execute(()->{ try{
            String safe=s.replaceAll("[\\p{Cntrl}\\\"\\\\]"," ");
            String q="mediatype:audio AND format:FLAC AND (licenseurl:http*creativecommons* OR licenseurl:http*publicdomain*) AND (title:\""+safe+"\" OR creator:\""+safe+"\" OR subject:\""+safe+"\")";
            String url="https://archive.org/advancedsearch.php?q="+Uri.encode(q)+"&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&fl%5B%5D=licenseurl&rows=30&page=1&output=json";
            JSONArray docs=getJson(url).getJSONObject("response").getJSONArray("docs");
            ui.post(()->{if(!valid(token))return; int count=0; for(int i=0;i<docs.length();i++){JSONObject o=docs.optJSONObject(i); if(o==null)continue; String license=license(o); String id=o.optString("identifier"); if(!allowedLicense(license)||id.isEmpty())continue; count++; String title=o.optString("title",id); LinearLayout c=card(title,o.optString("creator","Internet Archive")); c.addView(button("View FLAC tracks",false,()->openRelease(id,title)),new LinearLayout.LayoutParams(-1,dp(44))); } status.setText(count+" licensed releases found"); if(count==0)addNote("No matching releases. Try a shorter title, another artist, or an authorized direct FLAC link."); });
        }catch(Exception e){screenError(token,e);} });
    }
    private static String license(JSONObject o){ Object v=o.opt("licenseurl"); if(v instanceof JSONArray){JSONArray a=(JSONArray)v; return a.length()==1?a.optString(0):"";} return v instanceof String?(String)v:""; }
    private static boolean allowedLicense(String s){ try{ URI u=new URI(s); String host=u.getHost(); String p=u.getPath(); return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme())) && ("creativecommons.org".equalsIgnoreCase(host)||"www.creativecommons.org".equalsIgnoreCase(host)) && p!=null && (p.matches("/licenses/(by|by-sa|by-nd|by-nc|by-nc-sa|by-nc-nd)/[0-9.]+(/.*)?")||p.matches("/publicdomain/(zero|mark)/[0-9.]+(/.*)?")); }catch(Exception e){return false;} }
    private void openRelease(String id,String title){
        int token=++screenToken; results.removeAllViews(); status.setText("Loading tracks...");
        network.execute(()->{try{JSONObject obj=getJson("https://archive.org/metadata/"+Uri.encode(id)); JSONObject meta=obj.getJSONObject("metadata"); String lic=license(meta); JSONArray files=obj.getJSONArray("files");
            ui.post(()->{if(!valid(token))return; if(!allowedLicense(lic)){status.setText("No supported license confirmed for this release.");return;} status.setText(title); LinearLayout info=card("Source & license",lic); LinearLayout r=row(); weight(r,button("Source page",false,()->openBrowser("https://archive.org/details/"+Uri.encode(id)))); weight(r,button("License",false,()->openBrowser(lic))); info.addView(r); int count=0; for(int i=0;i<files.length();i++){JSONObject f=files.optJSONObject(i); if(f==null)continue; String name=f.optString("name"); if(!name.toLowerCase(Locale.ROOT).endsWith(".flac")||"true".equalsIgnoreCase(f.optString("private")))continue; String url="https://archive.org/download/"+Uri.encode(id)+"/"+Uri.encode(name,"/"); String track=f.optString("title",name); long size=f.optLong("size",0); addTrack(track,url,size>0?String.format(Locale.US,"FLAC / %.1f MB",size/1000000.0):"FLAC"); count++;} if(count==0)addNote("No accessible FLAC files were listed."); });
        }catch(Exception e){screenError(token,e);} });
    }
    private void addTrack(String title,String url,String desc){ LinearLayout c=card(title,desc); LinearLayout r=row(); weight(r,button("Stream",true,()->stream(title,url))); weight(r,button("Download",false,()->download(title,url))); c.addView(r); }
    private void openBrowser(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No browser available");}}
    private boolean valid(int t){return !isDestroyed()&&screenToken==t;}
    private void screenError(int token,Exception e){ui.post(()->{if(valid(token)){status.setText("Could not load results."); addNote(message(e));}});}
    private void directDialog(){
        LinearLayout l=column(); l.setPadding(dp(20),dp(10),dp(20),0); l.addView(text("Use only links you are authorized to stream or download. The file must be native FLAC.",14,MUTED)); EditText url=new EditText(this); url.setHint("https://example.org/track.flac");url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);l.addView(url); EditText name=new EditText(this);name.setHint("Track name (optional)");l.addView(name);
        new AlertDialog.Builder(this).setTitle("Direct FLAC link").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Open",(d,w)->{String u=url.getText().toString().trim();try{checkedUrl(u);String t=name.getText().toString().trim();if(t.isEmpty()){t=Uri.parse(u).getLastPathSegment();if(t==null||t.isEmpty())t="Untitled FLAC";}browsing=true;tabColors();screenToken++;results.removeAllViews();status.setText("Direct FLAC source");addTrack(t,u,"User-provided HTTPS source");}catch(Exception e){toast("Enter a valid HTTPS URL");}}).show();
    }
    private static URL checkedUrl(String s)throws Exception{URL u=new URL(s);if(!"https".equalsIgnoreCase(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null)throw new IOException("Only HTTPS links without embedded credentials are supported");return u;}
    private static HttpURLConnection connection(String url,boolean range)throws Exception{URL current=checkedUrl(url); for(int i=0;i<6;i++){ HttpURLConnection c=(HttpURLConnection)current.openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","FlacFlow/1.0");c.setRequestProperty("Accept-Encoding","identity");if(range)c.setRequestProperty("Range","bytes=0-3");try{int code=c.getResponseCode();if(code>=300&&code<400){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Invalid redirect");current=checkedUrl(new URL(current,loc).toString());c.disconnect();continue;} if(code<200||code>=300)throw new IOException("Server returned HTTP "+code);return c;}catch(Exception e){c.disconnect();throw e;}}throw new IOException("Too many redirects");}
    private static JSONObject getJson(String url)throws Exception{HttpURLConnection c=connection(url,false);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>16000000)throw new IOException("Response too large");}return new JSONObject(out.toString("UTF-8"));}finally{c.disconnect();}}
    private static byte[] flacHeader(InputStream in)throws IOException{byte[] h=new byte[4];int offset=0;while(offset<4){int n=in.read(h,offset,4-offset);if(n<0)break;offset+=n;}if(offset!=4||h[0]!='f'||h[1]!='L'||h[2]!='a'||h[3]!='C')throw new IOException("Source does not begin with a native FLAC header");return h;}
    private void stream(String title,String url){ releasePlayer(); final int token=++playToken;currentTitle=title;now.setText("Checking FLAC: "+title);network.execute(()->{try{HttpURLConnection c=connection(url,true);String resolved;try(InputStream in=c.getInputStream()){flacHeader(in);resolved=c.getURL().toString();}finally{c.disconnect();}ui.post(()->{if(!isDestroyed()&&token==playToken)prepare(title,resolved);});}catch(Exception e){ui.post(()->{if(!isDestroyed()&&token==playToken){now.setText("Unable to stream");toast(message(e));}});}});}
    private void prepare(String title,String source){ releasePlayer();currentTitle=title;now.setText("Loading: "+title);try{MediaPlayer p=new MediaPlayer();player=p;p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());p.setDataSource(source);p.setOnPreparedListener(mp->{if(player!=mp)return;ready=true;seek.setEnabled(true);now.setText(title);try{if(foreground){mp.start();toggle.setText("Pause");}}catch(Exception e){stopPlayback();toast(message(e));}});p.setOnCompletionListener(mp->{if(player==mp){toggle.setText("Play");}});p.setOnErrorListener((mp,what,extra)->{if(player==mp){releasePlayer();now.setText("Playback unavailable");toast("Device or source could not play this FLAC ("+what+", "+extra+")");}return true;});p.prepareAsync();}catch(Exception e){releasePlayer();now.setText("Playback unavailable");toast(message(e));}}
    private void togglePlay(){if(!ready||player==null)return;try{if(player.isPlaying()){player.pause();toggle.setText("Play");}else{player.start();toggle.setText("Pause");}}catch(Exception e){toast(message(e));}}
    private void stopPlayback(){playToken++;releasePlayer();now.setText("Choose a FLAC track");currentTitle="";}
    private void releasePlayer(){ready=false;if(player!=null){player.release();player=null;}if(seek!=null){seek.setEnabled(false);seek.setProgress(0);clock.setText("0:00 / 0:00");toggle.setText("Play");}}
    private final Runnable ticker=new Runnable(){public void run(){if(ready&&player!=null&&!dragging)try{int p=player.getCurrentPosition(),d=player.getDuration();if(d>0)seek.setProgress((int)((long)p*1000/d));clock.setText(time(p)+" / "+time(d));}catch(Exception ignored){}ui.postDelayed(this,500);}};
    private static String time(int ms){int s=Math.max(0,ms/1000);return String.format(Locale.US,"%d:%02d",s/60,s%60);}
    private static String filename(String title,String url){String s=title.replaceAll("[^\\p{L}\\p{N} ._-]","_").trim();if(s.toLowerCase(Locale.ROOT).endsWith(".flac"))s=s.substring(0,s.length()-5);if(s.isEmpty()||s.equals(".")||s.equals(".."))s="Track";if(s.length()>80)s=s.substring(0,80);return s+"-"+Integer.toHexString(url.hashCode())+".flac";}
    private void download(String title,String url){String name=filename(title,url); File dest=new File(library,name);if(dest.exists()){toast("Already downloaded");return;}if(!activeDownloads.add(name)){toast("Download already running");return;}downloadStatus.setVisibility(View.VISIBLE);downloadStatus.setText("Downloading "+title+"...");network.execute(()->{File temp=new File(library,name+".part");try{HttpURLConnection c=connection(url,false);try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(temp)){out.write(flacHeader(in));byte[] b=new byte[65536];long total=4,expected=c.getContentLengthLong(),last=0;int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();out.write(b,0,n);total+=n;if(total-last>1024*1024){last=total;long bytes=total;ui.post(()->{if(!isDestroyed())downloadStatus.setText(String.format(Locale.US,"Downloading %s / %.1f MB",title,bytes/1000000.0));});}}if(expected>=0&&total!=expected)throw new IOException("Incomplete download");if(total<=4)throw new IOException("Empty FLAC payload");}finally{c.disconnect();}if(!temp.renameTo(dest))throw new IOException("Could not save file");ui.post(()->downloadDone(name,"Saved: "+title));}catch(Exception e){temp.delete();ui.post(()->downloadDone(name,"Download failed: "+message(e)));}});}
    private void downloadDone(String name,String msg){activeDownloads.remove(name);if(isDestroyed())return;downloadStatus.setText(msg+(activeDownloads.isEmpty()?"":" / "+activeDownloads.size()+" still running"));if(!browsing)showLibrary();}
    private void showLibrary(){browsing=false;tabColors();screenToken++;results.removeAllViews();File[] files=library.listFiles(f->f.isFile()&&f.getName().endsWith(".flac"));if(files==null||files.length==0){status.setText("Offline library / 0 tracks");addNote("Downloaded FLAC files appear here. You can play them offline or export an original file to your device.");return;}Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));status.setText("Offline library / "+files.length+" tracks");for(File f:files){String label=f.getName().replaceFirst("-[0-9a-f]+\\.flac$","");LinearLayout c=card(label,String.format(Locale.US,"FLAC / %.1f MB",f.length()/1000000.0));LinearLayout r=row();weight(r,button("Play",true,()->{playToken++;prepare(label,f.getAbsolutePath());}));weight(r,button("Export",false,()->export(f)));weight(r,button("Delete",false,()->new AlertDialog.Builder(this).setMessage("Delete this offline copy?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{if(f.delete())showLibrary();else toast("Could not delete file");}).show()));c.addView(r);}}
    private void export(File f){exportFile=f;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("audio/flac");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,90);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=90||result!=RESULT_OK||data==null||data.getData()==null||exportFile==null)return;File f=exportFile;Uri dest=data.getData();exportFile=null;network.execute(()->{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(dest,"w")){if(out==null)throw new IOException("Cannot open export destination");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);ui.post(()->toast("FLAC exported"));}catch(Exception e){ui.post(()->toast("Export failed: "+message(e)));}});}
    private static String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private void toast(String s){if(!isDestroyed())Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onStart(){super.onStart();foreground=true;}
    @Override protected void onStop(){foreground=false;super.onStop();if(ready&&player!=null)try{if(player.isPlaying()){player.pause();toggle.setText("Play");}}catch(Exception ignored){}}
    @Override protected void onDestroy(){playToken++;screenToken++;releasePlayer();ui.removeCallbacks(ticker);network.shutdownNow();super.onDestroy();}
}
