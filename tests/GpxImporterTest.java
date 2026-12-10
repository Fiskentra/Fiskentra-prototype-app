import com.fiskentra.app.export.GpxExporter;
import com.fiskentra.app.export.GpxImporter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class GpxImporterTest {
    private static int passed;

    public static void main(String[] args) {
        String gpx11 = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n"
                + "<metadata><name>Lake  day</name></metadata>\n"
                + "<wpt lat=\"56.95\" lon=\"24.1\"><time>2026-05-01T06:30:00Z</time><name>Pike spot</name><type>Catch</type><desc>Weed &amp; edge</desc></wpt>\n"
                + "<wpt lat=\"56.96\" lon=\"24.2\"><name>Pier</name><type>geocache</type></wpt>\n"
                + "<wpt lat=\"95\" lon=\"24.2\"><name>Bad</name></wpt>\n"
                + "<wpt lat=\"x\" lon=\"24.2\"/>\n"
                + "<trk><name>Morning</name><trkseg><trkpt lat=\"56.9\" lon=\"24.0\"/><trkpt lat=\"56.91\" lon=\"24.01\"/></trkseg>"
                + "<trkseg><trkpt lat=\"56.92\" lon=\"24.02\"/><trkpt lat=\"56.93\" lon=\"24.03\"/><trkpt lat=\"200\" lon=\"1\"/></trkseg>"
                + "<trkseg><trkpt lat=\"56.94\" lon=\"24.04\"/></trkseg></trk>\n"
                + "<rte><rtept lat=\"57\" lon=\"24\"/><rtept lat=\"57.1\" lon=\"24.1\"/></rte>\n"
                + "</gpx>";
        GpxImporter.Result r = GpxImporter.parse(bytes(gpx11));
        check("Lake day".equals(r.name), "metadata name with collapsed spaces");
        check(r.waypoints.size() == 2, "two valid waypoints");
        GpxImporter.Waypoint pike = r.waypoints.get(0);
        check("Pike spot".equals(pike.name) && "Catch".equals(pike.type), "known type kept");
        check("Weed & edge".equals(pike.description), "description unescaped");
        check(pike.timestamp == 1777617000000L, "UTC time parsed");
        check("Waypoint".equals(r.waypoints.get(1).type), "unknown type becomes Waypoint");
        check(r.waypoints.get(1).timestamp == 0L, "missing time is zero");
        check(r.lines.size() == 2, "track and route lines");
        GpxImporter.Line track = r.lines.get(0);
        check("Morning".equals(track.name) && track.segments.size() == 2, "segments kept apart, single-point segment dropped");
        check(track.pointCount() == 4, "invalid track point skipped");
        check("Lake day".equals(r.lines.get(1).name), "unnamed route uses file name");
        check(r.skipped == 4, "skipped count: 2 waypoints, 1 track point, 1 lone point (" + r.skipped + ")");

        String gpx10 = "<gpx version=\"1.0\" xmlns=\"http://www.topografix.com/GPX/1/0\"><name>Old</name>"
                + "<wpt lat=\"60\" lon=\"16\"><time>2026-05-01T08:30:00+02:00</time></wpt></gpx>";
        GpxImporter.Result old = GpxImporter.parse(bytes(gpx10));
        check("Old".equals(old.name), "GPX 1.0 name");
        check(old.waypoints.get(0).timestamp == 1777617000000L, "offset time parsed");

        String noNs = "<gpx><wpt lat=\"60\" lon=\"16\"><time>2026-05-01T06:30:00</time></wpt></gpx>";
        check(GpxImporter.parse(bytes(noNs)).waypoints.get(0).timestamp == 1777617000000L, "no namespace, time without zone as UTC");

        rejects("<!DOCTYPE gpx [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><gpx><wpt lat=\"1\" lon=\"1\"><name>&x;</name></wpt></gpx>", "doctype rejected");
        rejects("<kml></kml>", "non-GPX root rejected");
        rejects("not xml", "garbage rejected");
        rejects("", "empty rejected");

        StringBuilder many = new StringBuilder("<gpx>");
        for (int i = 0; i < GpxImporter.MAX_WAYPOINTS + 5; i++) many.append("<wpt lat=\"50\" lon=\"10\"/>");
        GpxImporter.Result capped = GpxImporter.parse(bytes(many.append("</gpx>").toString()));
        check(capped.waypoints.size() == GpxImporter.MAX_WAYPOINTS && capped.skipped == 5, "waypoint limit");

        long start = 1_700_000_000_000L;
        String exported = GpxExporter.create("Round trip", start, start + 10_000,
                Arrays.asList(new double[]{60.1, 16.1, start + 1_000}, new double[]{60.2, 16.2, start + 2_000}),
                Arrays.asList(new GpxExporter.Waypoint(60.3, 16.3, start + 3_000, "Perch", "Catch", "Jig")));
        GpxImporter.Result round = GpxImporter.parse(bytes(exported));
        check(round.waypoints.size() == 1 && "Perch".equals(round.waypoints.get(0).name)
                && "Catch".equals(round.waypoints.get(0).type) && round.waypoints.get(0).timestamp == start + 3_000,
                "Fiskentra export round trip waypoint");
        check(round.lines.size() == 1 && round.lines.get(0).pointCount() == 2, "Fiskentra export round trip track");

        System.out.println("GpxImporter checks passed: " + passed);
    }

    private static byte[] bytes(String value) { return value.getBytes(StandardCharsets.UTF_8); }

    private static void rejects(String xml, String label) {
        try {
            GpxImporter.parse(bytes(xml));
        } catch (IllegalArgumentException expected) {
            passed++;
            return;
        }
        throw new AssertionError(label);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        passed++;
    }
}
