package com.fiskentra.app;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.fiskentra.app.ui.DesignScreens;
import com.fiskentra.app.ui.MapTilerMapView;
import com.fiskentra.app.model.*;
import java.util.*;

/** Debug-only visual fixture. Does not read or change the user's account or saved data. */
public final class DesignPreviewActivity extends ComponentActivity implements DesignScreens.Host {
    private DesignScreens design;
    private final DesignScreens.State state=new DesignScreens.State();
    private LinearLayout root;
    private String route;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { finish(); }
        });
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(DesignScreens.BG);getWindow().setNavigationBarColor(DesignScreens.BG);
        state.authMode=getIntent().getStringExtra("mode");if(state.authMode==null)state.authMode="signin";
        state.setupStep=getIntent().getIntExtra("step",0);
        state.gps=state.gpsEnabled=state.bluetooth=state.notifications=state.connected=true;
        state.offlineChecked=true;
        state.offlineStatus="No offline area saved";
        String offlineFixture=getIntent().getStringExtra("offline");
        if("ready".equals(offlineFixture)||"downloading".equals(offlineFixture)){
            state.offlineAvailable=true;state.offlinePacks=1;state.offlineRadiusKm=5;
            state.offlineLatitude=55.9421;state.offlineLongitude=37.5802;state.offlineStyle="Outdoor";
            state.offlineComplete="ready".equals(offlineFixture);state.offlineDownloading=!state.offlineComplete;
            state.offlineProgress=state.offlineComplete?100:46;state.offlineBytes=state.offlineComplete?104857600L:48234496L;
            state.offlineStatus=state.offlineComplete?"Ready offline":"Downloading · 46%";
        }
        state.singleTest=state.doubleTest=state.holdTest=state.setupStep==3;
        state.device="Flic 2";state.email="alex@example.com";state.name="Alex";
        if(!getIntent().getBooleanExtra("empty",false))loadFixture();
        if("log".equals(getIntent().getStringExtra("screen"))&&!getIntent().getBooleanExtra("empty",false))loadJournal(getIntent().getBooleanExtra("active",false));
        design=new DesignScreens(this,this);
        String requested=getIntent().getStringExtra("screen");
        SavedPoint editorPoint=new SavedPoint(501,55.9421,37.5802,System.currentTimeMillis(),"Waypoint","Reeds begin near the drop-off",null,null,"North inlet");
        if("catchEdit".equals(requested))editorPoint=new SavedPoint(1,55.9421,37.5802,System.currentTimeMillis(),"Catch","",null,new CatchDetails("Pike",68,3.4,"Wobbler 110 mm","",true,""));
        design.edit(editorPoint);
        go(requested==null?"profile":requested);
    }
    private void loadFixture(){
        long now=System.currentTimeMillis();
        WeatherSnapshot weather=new WeatherSnapshot(now,17,16,74,0.2,1012,8,225,2,"Europe/Berlin","Preview fixture");
        List<ForecastDay> days=new ArrayList<>();
        Calendar day=Calendar.getInstance();java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US);
        for(int i=0;i<5;i++){String date=format.format(day.getTime());days.add(new ForecastDay(date,i%2==0?2:3,11+i,19+i,20+i*8,0.2+i,8+i*2,225,date+"T06:20",date+"T20:10"));day.add(Calendar.DATE,1);}
        state.forecast=new WeatherForecast(now,55.9421,37.5802,"Europe/Berlin",weather,days);
        state.tripStarted=now-(4*60+18)*60000L;state.tripStopped=now;state.distanceKm=8.6;
        state.location=new Location("preview");state.location.setLatitude(55.9421);state.location.setLongitude(37.5802);state.location.setAccuracy(4);state.location.setTime(now);
        state.points=new ArrayList<>();String[] lures={"Wobbler","Spinner","Wobbler","Jig",""};
        for(int i=0;i<5;i++)state.points.add(new SavedPoint(i+1,55.9421+i*.00012,37.5802+i*.00013,state.tripStarted+(i*43+10)*60000L,"Catch","Preview fixture",weather,new CatchDetails("Pike",40+i*7,.8+i*.65,lures[i],"",true,"")));
        // An older catch proves that summary aggregation excludes other trips.
        state.points.add(new SavedPoint(99,55.94,37.58,state.tripStarted-60000L,"Catch","Outside preview trip",weather,new CatchDetails("Perch",20,.3,"Bait","",true,"")));
    }
    /** Trips of every shape: many days long, past midnight, nothing saved; plus points outside any trip. */
    private void loadJournal(boolean active){
        long now=System.currentTimeMillis(),hour=3600000L,dayMs=24*hour;
        List<FishingDay> days=new ArrayList<>();List<SavedPoint> points=new ArrayList<>();
        List<double[]> route=new ArrayList<>();for(int i=0;i<60;i++)route.add(new double[]{56.95+i*.0008,24.1+i*.0006,now-dayMs+i*60000d,0});
        Calendar base=Calendar.getInstance();base.set(Calendar.HOUR_OF_DAY,8);base.set(Calendar.MINUTE,15);base.set(Calendar.SECOND,0);long morning=base.getTimeInMillis();
        long[] starts={morning-dayMs,morning-13*dayMs,morning-17*dayMs+14*hour,morning-20*dayMs,morning-40*dayMs};
        long[] ends={active?0:morning-dayMs+6*hour,morning-2*dayMs,morning-17*dayMs+19*hour,morning-20*dayMs+2*hour,morning-40*dayMs+5*hour};
        int[] codes={3,71,61,0,2};double[] degrees={2,-4,5,7,9};
        for(int i=0;i<starts.length;i++)days.add(new FishingDay(starts[i],starts[i],ends[i],new WeatherSnapshot(starts[i],degrees[i],degrees[i]-2,80,0,1012,12,225,codes[i],"Europe/Riga","Preview fixture"),ends[i]==0?null:new WeatherSnapshot(ends[i],degrees[i]+i,degrees[i],80,0,1012,12,225,3,"Europe/Riga","Preview fixture"),i==0?route:Collections.emptyList()));
        String[] types={"Catch","Catch","Waypoint","Tackle change","Catch","Hazard"};
        for(int i=0;i<6;i++)points.add(journalPoint(600+i,starts[0]+(i+1)*40*60000L,types[i],starts[0],i==2?"Reeds begin near the drop-off, two boats were anchored further out and the bottom falls to nine metres":""));
        points.add(journalPoint(610,starts[1]+3*hour,"Catch",starts[1],""));points.add(journalPoint(611,starts[1]+5*dayMs,"Camp",starts[1],""));
        points.add(journalPoint(612,starts[2]+hour,"Catch",starts[2],""));points.add(journalPoint(613,starts[2]+4*hour,"Catch",starts[2],"Took it on the drop"));
        points.add(journalPoint(614,morning-15*dayMs,"Waypoint",0,""));points.add(journalPoint(615,morning-41*dayMs,"Camp",0,"Good place for a tent"));
        state.days=days;state.points=points;state.active=active;
    }
    private SavedPoint journalPoint(long id,long time,String type,long trip,String note){
        WeatherSnapshot weather=new WeatherSnapshot(time,3,1,80,0,1012,12,225,3,"Europe/Riga","Preview fixture");
        return new SavedPoint(id,56.95,24.1,time,type,note,weather,"Catch".equals(type)?new CatchDetails(id%2==0?"Pike":"Perch",40+id%30,.8+id%7*.4,"Wobbler","",true,""):null).withTripId(trip);
    }
    public DesignScreens.State read(){return state;}
    public void go(String screen){if(screen.startsWith("auth:")){state.authMode=screen.substring(5);screen="profile";}route=screen;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(DesignScreens.BG);root.addView(design.create(screen),new LinearLayout.LayoutParams(-1,0,1));if(!screen.equals("profile")&&!screen.equals("flicSetup")&&!screen.equals("onboarding")&&!screen.equals("profileSetup")&&!screen.equals("flicRequired"))root.addView(design.navigation(screen));setContentView(root);root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});root.requestApplyInsets();}
    public void command(String action){if(action.equals("setupNext")){state.setupStep=Math.min(3,state.setupStep+1);go(route);}else if(action.equals("setupBack")){state.setupStep=Math.max(0,state.setupStep-1);go(route);}else if(action.equals("metric")||action.equals("imperial")){state.imperial=action.equals("imperial");go(route);}else Toast.makeText(this,"Visual fixture only — no user data changed",Toast.LENGTH_SHORT).show();}
    public void species(String species){state.species=species;go(route);}
    public MapTilerMapView map(){MapTilerMapView map=new MapTilerMapView(this);map.setData(state.location,state.points,Collections.emptyList(),null);return map;}
    public void point(SavedPoint p,String action){}
    public void trip(FishingDay day){go("tripSummary");}
    public void savePoint(SavedPoint p,String title,String type,String note){Toast.makeText(this,"Preview saved · no user data changed",Toast.LENGTH_SHORT).show();go("saved");}
    public void saveCatch(SavedPoint p,CatchDetails d){}
    public String syncLabel(SavedPoint p){return "Preview";}
    public int syncColor(SavedPoint p){return DesignScreens.MUTED;}
    public void auth(boolean signup,boolean recover,EditText name,EditText email,EditText password,EditText confirm){if(!email.getText().toString().contains("@")){email.setError("Enter a valid email address");return;}command("auth");}
    public View legacy(String screen){TextView t=new TextView(this);t.setText(R.string.ui_debug_fixture);return t;}
}
