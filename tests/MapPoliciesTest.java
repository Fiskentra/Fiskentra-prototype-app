import com.fiskentra.app.model.*;
import java.time.*;
import java.util.*;
public final class MapPoliciesTest {
    private static int checks;
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        check(MapCameraPolicy.locateZoom(6)==16&&MapCameraPolicy.locateZoom(15)==16,"locating from far away comes closer");
        check(MapCameraPolicy.locateZoom(15.5)==15.5&&MapCameraPolicy.locateZoom(18)==18,"locating keeps a close zoom");
        for(boolean imperial:new boolean[]{false,true})for(double lat:new double[]{0,57,-80})for(double zoom=1;zoom<=21;zoom+=.1){
            MapScalePolicy.Ruler ruler=MapScalePolicy.ruler(lat,zoom,64,imperial);String[] label=ruler.label(1).split(" ");
            double unit=label[1].equals("km")?1000:label[1].equals("m")?1:label[1].equals("mi")?1609.344:.3048;
            double width=Double.parseDouble(label[0])*unit/(156543.03392*Math.cos(Math.toRadians(lat))/Math.pow(2,zoom));
            check(Math.abs(width-ruler.stepDp)<.01*width&&ruler.stepDp>=63.99&&ruler.stepDp<=160.01,"ruler mark matches its label "+ruler.label(1)+" at zoom "+zoom+" width "+width);
        }
        MapScalePolicy.Ruler ruler=MapScalePolicy.ruler(57,14.4,64,false);
        check(ruler.label(0).equals("0")&&ruler.label(1).equals("500 m")&&ruler.label(2).equals("1 km")&&ruler.label(3).equals("1.5 km"),"metric ruler labels");
        check(MapScalePolicy.ruler(57,14.4,64,true).label(2).equals("2000 ft")&&MapScalePolicy.ruler(57,13,64,true).label(1).equals("0.5 mi"),"imperial ruler labels");
        check(MapScalePolicy.ruler(Double.NaN,10,64,false)==null,"no ruler without a position");
        MapCameraPolicy camera=new MapCameraPolicy();check(camera.mode()==MapCameraPolicy.Mode.FREE,"free initial");camera.locate(false);check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_POSITION,"locate position");camera.locate(false);check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_POSITION,"unknown direction cannot rotate");camera.locate(true);check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_HEADING,"second locate heading");camera.gesture();camera.orientation(5,90,0,true);check(camera.mode()==MapCameraPolicy.Mode.FREE,"GPS after gesture stays free");camera.north();check(camera.mode()==MapCameraPolicy.Mode.FREE,"north keeps free");camera.locate(true);camera.locate(true);camera.north();check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_POSITION,"north leaves heading");camera.restore("bad legacy state");check(camera.mode()==MapCameraPolicy.Mode.FREE,"unknown state safe");
        camera=new MapCameraPolicy();check(camera.orientation(0,200,359,true)==359,"sensor used at rest");check(Math.abs(MapCameraPolicy.delta(359,1)-2)<.001,"north wrap shortest arc");check(camera.orientation(0,200,1,true)==359,"deadband at north");check(camera.orientation(0,200,20,true)<20,"angle smoothed across north");camera=new MapCameraPolicy();check(Double.isNaN(camera.orientation(0,180,20,false)),"poor sensor no random bearing");check(camera.orientation(2,90,0,true)==90,"course at walking threshold");double kept=camera.orientation(1.4,90,270,true);check(kept==90,"hysteresis keeps stable course");check(camera.orientation(1,90,270,true)!=90,"slow speed uses sensor");
        camera=new MapCameraPolicy();camera.orientation(0,Double.NaN,90,true,1000,1000);camera.locate(camera.orientationAvailable());camera.locate(camera.orientationAvailable());check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_HEADING,"fresh sensor enables heading follow");
        Object[][] labels={{0d,"0\u00b0 N"},{22d,"22\u00b0 N"},{23d,"23\u00b0 NE"},{40d,"40\u00b0 NE"},{180d,"180\u00b0 S"},{337d,"337\u00b0 NW"},{338d,"338\u00b0 N"},{359.6,"0\u00b0 N"},{-90d,"270\u00b0 W"}};
        for(Object[] label:labels)check(MapCameraPolicy.directionLabel((Double)label[0]).equals(label[1]),"direction label "+label[1]);
        double expired=camera.orientation(0,Double.NaN,90,true,1000,4001);
        check(Double.isNaN(expired)&&!camera.orientationAvailable(),"expired sensor removes live direction instead of drawing the previous angle");
        check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_POSITION,"heading loss degrades to position follow");camera.locate(camera.orientationAvailable());check(camera.mode()==MapCameraPolicy.Mode.FOLLOW_POSITION,"locate cannot reenter heading with expired source");
        double recovered=camera.orientation(0,Double.NaN,180,true,4500,4500);
        check(Double.isFinite(recovered)&&camera.orientationAvailable(),"fresh sensor restores live direction");
        check(recovered>90&&recovered<180,"heading recovery preserves internal smoothing history");
        check(Double.isNaN(camera.orientation(0,Double.NaN,180,false,4500,4501))&&!camera.orientationAvailable(),"unreliable sample removes the live direction immediately");
        check(Double.isFinite(camera.orientation(2,270,90,true,1000,5000))&&camera.orientationAvailable(),"fresh motion course survives stale sensor");
        check(Double.isNaN(camera.orientation(0,Double.NaN,90,true,1000,5001))&&!camera.orientationAvailable(),"stopping cannot display the previous course with an expired sensor");
        check(Double.isNaN(camera.orientation(2,Double.NaN,90,true,1000,5002)),"moving without a usable course or sensor does not resurrect a stored angle");
        check(!MapCameraPolicy.sensorFresh(6000,5000)&&!MapCameraPolicy.sensorFresh(0,5000),"future and missing sensor timestamps rejected");
        long now=40_000_000_000L;check(LocationQualityPolicy.fresh(now-29_000_000_000L,now),"29 seconds fresh");check(!LocationQualityPolicy.fresh(now-31_000_000_000L,now),"31 seconds stale");check(!LocationQualityPolicy.fresh(now,1),"reboot monotonic origin rejected");check(!LocationQualityPolicy.fresh(0,now),"unknown clock not fresh");check(LocationQualityPolicy.track(now,now,75),"75m track allowed");check(!LocationQualityPolicy.guidance(now,now,75),"75m guidance rejected");check(LocationQualityPolicy.guidance(now,now,50),"50m guidance allowed");check(!LocationQualityPolicy.arrival(now,now,50),"50m arrival rejected");check(LocationQualityPolicy.arrival(now,now,25),"25m arrival allowed");check(!LocationQualityPolicy.accuracy(Double.NaN),"unknown accuracy no halo");check(!LocationQualityPolicy.accuracy(0),"zero accuracy no fake halo");
        check(LocationQualityPolicy.guidance(now-30_000_000_000L,now,50),"guidance accepts the freshness and accuracy boundaries");
        check(!LocationQualityPolicy.guidance(now-30_000_000_001L,now,5),"guidance pauses after freshness expires even with good accuracy");
        check(!LocationQualityPolicy.guidance(now,now,50.001),"guidance pauses immediately beyond the 50m accuracy gate");
        for(double accuracy:new double[]{Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,0,-1})
            check(!LocationQualityPolicy.guidance(now,now,accuracy),"fresh fix with unusable accuracy cannot provide guidance: "+accuracy);
        check(!LocationQualityPolicy.guidance(0,now,5)&&!LocationQualityPolicy.guidance(now+1,now,5),"guidance rejects missing and future timestamps");
        check(LocationQualityPolicy.guidance(now+1,now+1,10),"new reliable fix restores guidance after quality loss");
        for(double lat:new double[]{0,52,80})for(double meters:new double[]{10,50,150}){double[] edge=LocationQualityPolicy.offset(lat,24,meters,90);check(Math.abs(FieldNavigation.distance(lat,24,edge[0],edge[1])-meters)<.1,"metric accuracy geometry latitude "+lat+" radius "+meters);}
        check(LocationQualityPolicy.state(false,true,true,now,now)==LocationQualityPolicy.State.PERMISSION_REQUIRED,"permission distinct");check(LocationQualityPolicy.state(true,false,true,now,now)==LocationQualityPolicy.State.LOCATION_DISABLED,"disabled distinct");
        long[] dst=MapFilterPolicy.dates(LocalDate.of(2026,3,29),LocalDate.of(2026,3,29),ZoneId.of("Europe/Berlin"));check(dst[1]-dst[0]==23*3600000L,"DST start local day 23h");long[] fall=MapFilterPolicy.dates(LocalDate.of(2026,10,25),LocalDate.of(2026,10,25),ZoneId.of("Europe/Berlin"));check(fall[1]-fall[0]==25*3600000L,"DST end local day 25h");
        SavedPoint first=new SavedPoint(1,52,24,dst[0],"Catch","").withTripId(100).withFavorite(true);SavedPoint second=new SavedPoint(2,52,24,dst[0]+1,"Camp","").withTripId(101);SavedPoint unknown=new SavedPoint(3,52,24,dst[1],"Legacy unknown","");SavedPoint pending=new SavedPoint(4,Double.NaN,Double.NaN,dst[0],"Catch","").withTripId(100);
        MapFilterPolicy f=new MapFilterPolicy("current","",0,Long.MAX_VALUE,Arrays.asList("Catch","Camp"),false);check(f.matches(first,"100")&&!f.matches(second,"100"),"two trips same day separated");check(f.matches(pending,"100"),"no location records counted by same predicate");check(!f.matches(first,"0"),"no active trip not all history");f=new MapFilterPolicy("all","",0,Long.MAX_VALUE,Arrays.asList("Catch","Camp"),false);check(f.matches(first,"0")&&f.matches(second,"0"),"types OR");f=new MapFilterPolicy("all","",0,Long.MAX_VALUE,Arrays.asList("Catch","Camp"),true);check(f.matches(first,"0")&&!f.matches(second,"0"),"favorite AND");f=new MapFilterPolicy("all","",0,Long.MAX_VALUE,Collections.emptyList(),false);check(f.apply(Arrays.asList(first,second),"0").isEmpty(),"no types explicitly empty");f=new MapFilterPolicy("dates","",dst[0],dst[1],Arrays.asList(MapFilterPolicy.TYPES),false);check(f.matches(first,"0")&&!f.matches(unknown,"0"),"dates half open");check(MapFilterPolicy.all().matches(unknown,"0"),"unknown legacy types visible in all");
        Set<String> oldAll=new HashSet<>(Arrays.asList("Catch","Waypoint","Camp","Hazard","Tackle change","Other"));
        check(!new MapFilterPolicy("all","",0,Long.MAX_VALUE,MapFilterPolicy.upgradeTypes(oldAll),false).active(),"every type shown before stays every type");
        check(MapFilterPolicy.upgradeTypes(Collections.singleton("Catch")).equals(Collections.singleton("Catch")),"a narrow filter stays narrow");
        for(String type:PointMetadata.TYPES)check(MapFilterPolicy.category(type).equals(type),"filter knows "+type);
        List<FishingDay> sessions=Arrays.asList(new FishingDay(10,101,200),new FishingDay(20,200,300),new FishingDay(30,99,100));
        SavedPoint owned=new SavedPoint(10,52,24,150,"Catch","").withTripId(10);
        SavedPoint moved=owned.withTripId(20);
        SavedPoint assignedOutsideTime=new SavedPoint(11,52,24,80,"Catch","").withTripId(10);
        SavedPoint noFix=new SavedPoint(12,Double.NaN,Double.NaN,150,"Catch","").withTripId(10);
        SavedPoint earlyFlic=new SavedPoint(13,52,24,100,"Waypoint","").withTripId(100);
        List<SavedPoint> events=TripEventPolicy.forTrack(Arrays.asList(owned,moved,assignedOutsideTime,noFix,earlyFlic,owned.withTripId(0),owned.withTripId(30)),sessions,100,200);
        check(events.size()==4,"events use session IDs, exclude reassigned, unassigned and adjacent sessions");
        check(events.contains(assignedOutsideTime),"manual assignment takes priority over capture time");
        check(events.contains(noFix),"trip events retain captures without GPS");
        check(events.contains(earlyFlic),"recording ID before fishing day creation remains included");
        check(!events.contains(moved),"move to another trip immediately removes event from summary");
        check(TripEventPolicy.forTrack(Arrays.asList(owned),sessions,0,200).isEmpty(),"no recording has no events");
        check(TripEventPolicy.forTrack(Arrays.asList(owned),sessions,200,100).isEmpty(),"invalid interval does not expose history");
        check(TripEventPolicy.forTrack(Arrays.asList(owned),Arrays.asList(new FishingDay(10,101,0)),100,Long.MAX_VALUE).size()==1,"active sessions included");
        boolean immutable=false;try{events.clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"event snapshot immutable");
        System.out.println("PASS "+checks+" map camera/GPS/filter/trip checks");
    }
}
