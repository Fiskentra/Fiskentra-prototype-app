import com.fiskentra.app.search.*;
import java.util.*;
import java.util.concurrent.*;

public class PlaceSearchTest {
    private static int checks;
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static final String VALID = "{\"places\":[{\"id\":\"lake.1\",\"displayName\":{\"text\":\"Озеро & lake\"},\"formattedAddress\":\"Озеро & lake, Latvia\",\"location\":{\"latitude\":56.8,\"longitude\":24.2},\"viewport\":{\"low\":{\"latitude\":56,\"longitude\":24},\"high\":{\"latitude\":57,\"longitude\":25}},\"types\":[\"lake\",\"natural_feature\"]}]}";
    private static void malformed(String value) throws Exception { try { GooglePlaceSearch.parse(value,1); throw new AssertionError("accepted malformed"); } catch(PlaceSearchProvider.Failure failure) { check(failure.category == PlaceSearchProvider.Error.MALFORMED,"malformed categorized"); } }
    private static PlaceSearchProvider.Request query(String text) { return new PlaceSearchProvider.Request(text,Double.NaN,Double.NaN,null); }
    public static void main(String[] args) throws Exception {
        PlaceResult value = GooglePlaceSearch.parse(VALID,123).get(0);
        check(value.latitude == 56.8 && value.longitude == 24.2,"coordinates");
        check(value.name.equals("Озеро & lake") && value.context.equals("Latvia"),"Unicode name kept, not repeated in the address");
        check(value.areaDestination() && value.bounds()[0] == 24 && value.bounds()[3] == 57,"lake needs an exact destination");
        String address = VALID.replace("Озеро & lake", "Main Street 12A").replace("\"lake\",\"natural_feature\"", "\"premise\",\"street_address\"");
        PlaceResult home = GooglePlaceSearch.parse(address, 123).get(0);
        check(home.name.equals("Main Street 12A") && home.context.equals("Latvia"), "house number kept");
        check(!home.areaDestination() && home.bounds()!=null, "address with building bounds can start a route");
        PlaceResult unnamed = GooglePlaceSearch.parse(address.replace("\"displayName\":{\"text\":\"Main Street 12A\"},", ""), 1).get(0);
        check(unnamed.name.equals("Main Street 12A, Latvia") && unnamed.context.isEmpty(), "address stands in for a missing name");
        String[][] kinds = {{"route","true"},{"river","true"},{"locality\",\"political","true"},{"administrative_area_level_1\",\"political","true"},{"sublocality_level_1\",\"political","true"},{"park\",\"point_of_interest","true"},{"natural_feature","true"},{"marina\",\"point_of_interest","false"},{"store\",\"establishment","false"}};
        for (String[] kind : kinds) check(GooglePlaceSearch.parse(VALID.replace("lake\",\"natural_feature", kind[0]), 1).get(0).areaDestination() == Boolean.parseBoolean(kind[1]), "area or exact spot: " + kind[0]);
        check(!GooglePlaceSearch.parse(VALID.replace(",\"types\":[\"lake\",\"natural_feature\"]", ""), 1).get(0).areaDestination(), "missing types");
        for(String type:Arrays.asList("water", "municipality", "locality", "road", "postal_code", "poi · lake", "poi · park")) {
            PlaceResult area=new PlaceResult("test","area", "Area","",type,56,24,null,"",false,1);
            check(area.areaDestination(), "broad result needs exact destination: "+type);
        }
        PlaceResult parking=new PlaceResult("test","parking", "Parking","","poi · car_park",56,24,new double[]{24,56,25,57},"",false,1);
        check(!parking.areaDestination(), "parking POI is not mistaken for a natural park");
        check(new PlaceResult("test","unknown","Unknown",""," · ",56,24,new double[]{24,56,25,57},"",false,1).areaDestination(), "empty type tokens safely retain conservative area behavior");
        check(!value.cached && value.fetchedAtUtc == 123,"live result metadata");
        check(value.attribution.equals("Google Maps"),"Google attribution");
        double[] box = value.bounds(); box[0] = 0; check(value.bounds()[0] == 24,"bounds immutable");
        check(GooglePlaceSearch.parse("{}",1).isEmpty() && GooglePlaceSearch.parse("{\"places\":[]}",1).isEmpty(),"nothing found is empty not malformed");
        malformed("not json"); malformed("{\"error\":{\"code\":500}}"); malformed(VALID.replace("56.8","156.8")); malformed(VALID.replace("\"id\":\"lake.1\",",""));
        malformed(VALID.replace("\"location\":{\"latitude\":56.8,\"longitude\":24.2},",""));
        check(GooglePlaceSearch.parse(VALID.replace("\"longitude\":25","\"longitude\":23"),1).get(0).bounds() == null,"invalid bounds discarded");
        org.json.JSONObject near = new org.json.JSONObject(GooglePlaceSearch.requestBody(new PlaceSearchProvider.Request("Камыш & \"/?#",56,24,null)));
        check(near.getString("textQuery").equals("Камыш & \"/?#"),"any text survives");
        org.json.JSONObject circle = near.getJSONObject("locationBias").getJSONObject("circle");
        check(circle.getJSONObject("center").getDouble("latitude") == 56 && circle.getJSONObject("center").getDouble("longitude") == 24 && !near.has("locationRestriction"),"map center is only a preference");
        org.json.JSONObject inside = new org.json.JSONObject(GooglePlaceSearch.requestBody(new PlaceSearchProvider.Request("Lake",56,24,new double[]{20,50,30,60})));
        org.json.JSONObject box2 = inside.getJSONObject("locationRestriction").getJSONObject("rectangle");
        check(!inside.has("locationBias") && box2.getJSONObject("low").getDouble("latitude") == 50 && box2.getJSONObject("high").getDouble("longitude") == 30,"explicit area bounds");
        org.json.JSONObject anywhere = new org.json.JSONObject(GooglePlaceSearch.requestBody(query("lake")));
        check(!anywhere.has("locationBias") && !anywhere.has("locationRestriction"),"no map center, no preference");
        GooglePlaceSearch provider = new GooglePlaceSearch("test-placeholder","test","");
        try { new GooglePlaceSearch("","test","").search(query("lake"),new PlaceSearchProvider.Cancellation()); throw new AssertionError("missing key accepted"); } catch(PlaceSearchProvider.Failure failure) { check(failure.category == PlaceSearchProvider.Error.CONFIGURATION,"empty key config error"); }
        check(GooglePlaceSearch.httpFailure(403,null,0).category == PlaceSearchProvider.Error.CONFIGURATION,"403 key restriction");
        check(GooglePlaceSearch.httpFailure(429,"60",0).retryAfterMillis == 60000,"429 seconds retry-after");
        check(GooglePlaceSearch.retryMillis("Wed, 21 Oct 2015 07:28:00 GMT",1445412420000L) == 60000,"HTTP date retry-after");
        check(GooglePlaceSearch.retryMillis("broken",0) == 30000,"invalid retry-after bounded default");
        check(LocalPointSearch.matches("ЩУКА","Щука у камышей","catch","note"),"local Cyrillic case insensitive");
        check(LocalPointSearch.matches("REEDS",null,"waypoint","Near reeds") && LocalPointSearch.matches("",null,null,null),"local notes and null-safe query without network");
        PlaceSearchProvider.Cancellation cancelled = new PlaceSearchProvider.Cancellation(); cancelled.cancel();
        try { provider.search(query("lake"),cancelled); throw new AssertionError("cancel ignored"); } catch(PlaceSearchProvider.Failure failure) { check(failure.category == PlaceSearchProvider.Error.CANCELLED,"pre-cancelled search does no IO"); }
        QueueExecutor io = new QueueExecutor(); ManualTimer timer = new ManualTimer(); List<Runnable> deliver = new ArrayList<>(); List<String> requests = new ArrayList<>(); List<PlaceSearchController.State> states = new ArrayList<>();
        PlaceSearchController controller = new PlaceSearchController((request,cancel) -> { requests.add(request.query); return GooglePlaceSearch.parse(VALID,1); },deliver::add,timer,io,() -> timer.now);
        controller.search(query("a"),states::add); timer.advance(1000); io.runAll(); check(requests.isEmpty(),"minimum two characters");
        controller.search(query("la"),states::add); timer.advance(200); controller.search(query("lake"),states::add); timer.advance(599); io.runAll(); check(requests.isEmpty(),"debounce restarts");
        timer.advance(1); io.runAll(); check(requests.equals(Arrays.asList("lake")),"one debounced provider call");
        // Delivery deliberately arrives backwards, including an already completed obsolete response.
        controller.search(query("river"),states::add); timer.advance(600); io.runAll(); Collections.reverse(deliver); for(Runnable call:deliver)call.run(); deliver.clear();
        check(states.stream().filter(s -> s.status == PlaceSearchController.Status.RESULTS).count() == 1,"latest wins despite old delivery and ineffective network cancellation");
        states.clear(); controller.search(query("bay"),states::add); timer.advance(600); controller.close(); io.runAll(); for(Runnable call:deliver)call.run(); check(states.isEmpty(),"leaving screen cancels queued callbacks");
        QueueExecutor rateIo = new QueueExecutor(); ManualTimer rateTimer = new ManualTimer(); List<PlaceSearchController.State> rateStates = new ArrayList<>(); int[] attempts={0};
        PlaceSearchController rate = new PlaceSearchController((request,cancel) -> { attempts[0]++; throw new PlaceSearchProvider.Failure(PlaceSearchProvider.Error.RATE_LIMIT,5000); },Runnable::run,rateTimer,rateIo,()->rateTimer.now);
        rate.search(query("lake"),rateStates::add); rateTimer.advance(600); rateIo.runAll(); rate.search(query("river"),rateStates::add); rateTimer.advance(600); rateIo.runAll(); check(attempts[0]==1,"Retry-After prevents requests even for new query");
        rateTimer.advance(5000); rate.search(query("river"),rateStates::add); rateTimer.advance(600); rateIo.runAll(); check(attempts[0]==2,"retry available after provider cooldown"); rate.close();
        QueueExecutor slowIo = new QueueExecutor(); ManualTimer slowTimer = new ManualTimer(); List<PlaceSearchController.State> slowStates = new ArrayList<>();
        PlaceSearchController slow = new PlaceSearchController((request,cancel)->Collections.emptyList(),Runnable::run,slowTimer,slowIo,()->slowTimer.now);
        slow.search(query("lake"),slowStates::add); slowTimer.advance(600); slowTimer.advance(10000);
        check(slowStates.get(slowStates.size()-1).failure.category==PlaceSearchProvider.Error.TIMEOUT,"whole operation timeout independent of transport"); slowIo.runAll(); check(slowStates.get(slowStates.size()-1).status==PlaceSearchController.Status.ERROR,"late success cannot replace timeout"); slow.close();
        for(PlaceSearchProvider.Error error:Arrays.asList(PlaceSearchProvider.Error.OFFLINE,PlaceSearchProvider.Error.TIMEOUT,PlaceSearchProvider.Error.MALFORMED,PlaceSearchProvider.Error.CONFIGURATION)) {
            QueueExecutor errIo=new QueueExecutor(); ManualTimer errTimer=new ManualTimer(); List<PlaceSearchController.State> errStates=new ArrayList<>();
            PlaceSearchController errors=new PlaceSearchController((request,cancel)->{throw new PlaceSearchProvider.Failure(error);},Runnable::run,errTimer,errIo,()->errTimer.now);
            errors.search(query("lake"),errStates::add);errTimer.advance(600);errIo.runAll();check(errStates.get(errStates.size()-1).failure.category==error,"error propagated: "+error);errors.close();
        }
        System.out.println("PASS "+checks+" place-search checks");
    }
    private static class QueueExecutor extends AbstractExecutorService {
        final List<Runnable> tasks=new ArrayList<>(); boolean stopped;
        public void execute(Runnable runnable){tasks.add(runnable);} void runAll(){List<Runnable> copy=new ArrayList<>(tasks);tasks.clear();for(Runnable task:copy)task.run();}
        public void shutdown(){stopped=true;}public List<Runnable> shutdownNow(){stopped=true;return new ArrayList<>(tasks);}public boolean isShutdown(){return stopped;}public boolean isTerminated(){return stopped;}public boolean awaitTermination(long timeout,TimeUnit unit){return stopped;}
    }
    private static final class ManualTimer extends QueueExecutor implements ScheduledExecutorService {
        long now; final List<Task<?>> scheduled=new ArrayList<>();
        void advance(long millis){now+=millis; boolean again;do{again=false;for(Task<?> task:new ArrayList<>(scheduled))if(task.when<=now&&!task.isDone()){task.run();again=true;}}while(again);}
        public ScheduledFuture<?> schedule(Runnable r,long delay,TimeUnit unit){return schedule(Executors.callable(r,null),delay,unit);}
        public <V> ScheduledFuture<V> schedule(Callable<V> c,long delay,TimeUnit unit){Task<V> t=new Task<>(c,now+unit.toMillis(delay));scheduled.add(t);return t;}
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable r,long a,long b,TimeUnit u){throw new UnsupportedOperationException();}
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable r,long a,long b,TimeUnit u){throw new UnsupportedOperationException();}
        final class Task<V> extends FutureTask<V> implements ScheduledFuture<V>{final long when;Task(Callable<V>c,long when){super(c);this.when=when;}public long getDelay(TimeUnit u){return u.convert(when-now,TimeUnit.MILLISECONDS);}public int compareTo(Delayed other){return Long.compare(getDelay(TimeUnit.MILLISECONDS),other.getDelay(TimeUnit.MILLISECONDS));}}
    }
}
