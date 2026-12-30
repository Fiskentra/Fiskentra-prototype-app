package com.fiskentra.app.export;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** Reads waypoints and track/route lines from a GPX 1.0/1.1 file without touching app storage. */
public final class GpxImporter {
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int MAX_WAYPOINTS = 500;
    public static final int MAX_LINE_POINTS = 50_000;
    private static final Set<String> KNOWN_TYPES = new HashSet<>(Arrays.asList(
            "Waypoint", "Fishing spot", "Catch", "Bottom", "Launch", "Tackle change", "Camp", "Hazard", "Sighting"));

    public static final class Waypoint {
        public final double latitude, longitude;
        /** UTC millis from the file, or 0 when the file has no usable time. */
        public final long timestamp;
        public final String name, type, description;
        Waypoint(double latitude, double longitude, long timestamp, String name, String type, String description) {
            this.latitude = latitude; this.longitude = longitude; this.timestamp = timestamp;
            this.name = name; this.type = type; this.description = description;
        }
    }

    public static final class Line {
        public final String name;
        /** Segments of {lat, lon}; a new segment starts at every trkseg break. */
        public final List<List<double[]>> segments;
        Line(String name, List<List<double[]>> segments) { this.name = name; this.segments = segments; }
        public int pointCount() { int n = 0; for (List<double[]> s : segments) n += s.size(); return n; }
    }

    public static final class Result {
        public final String name;
        public final List<Waypoint> waypoints;
        public final List<Line> lines;
        /** Waypoints or line points left out because of invalid coordinates or the import limits. */
        public final int skipped;
        Result(String name, List<Waypoint> waypoints, List<Line> lines, int skipped) {
            this.name = name; this.waypoints = Collections.unmodifiableList(waypoints);
            this.lines = Collections.unmodifiableList(lines); this.skipped = skipped;
        }
        public boolean isEmpty() { return waypoints.isEmpty() && lines.isEmpty(); }
    }

    private GpxImporter() {}

    /** @throws IllegalArgumentException when the bytes are not a readable GPX document. */
    public static Result parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("The file is empty");
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("The file is larger than 10 MB");
        String head = new String(bytes, 0, Math.min(bytes.length, 4096), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        // Document type declarations can pull in external entities; GPX never needs one.
        if (head.contains("<!doctype") || head.contains("<!entity"))
            throw new IllegalArgumentException("The file contains a document type declaration");
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            // The default handler prints parse errors to stderr; the exception already carries them.
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
            document = builder.parse(new ByteArrayInputStream(bytes));
        } catch (Exception error) {
            throw new IllegalArgumentException("The file is not valid XML", error);
        }
        Element root = document.getDocumentElement();
        if (root == null || !"gpx".equals(local(root))) throw new IllegalArgumentException("The file is not a GPX document");

        int[] skipped = {0};
        String fileName = "";
        Element metadata = child(root, "metadata");
        if (metadata != null) fileName = text(child(metadata, "name"));
        if (fileName.isEmpty()) fileName = text(child(root, "name"));

        List<Waypoint> waypoints = new ArrayList<>();
        for (Element wpt : children(root, "wpt")) {
            double[] at = coordinate(wpt);
            if (at == null || waypoints.size() >= MAX_WAYPOINTS) { skipped[0]++; continue; }
            String type = text(child(wpt, "type"));
            waypoints.add(new Waypoint(at[0], at[1], time(text(child(wpt, "time"))), text(child(wpt, "name")),
                    KNOWN_TYPES.contains(type) ? type : "Waypoint", text(child(wpt, "desc"))));
        }

        List<Line> lines = new ArrayList<>();
        int[] budget = {MAX_LINE_POINTS};
        for (Element trk : children(root, "trk")) {
            List<List<double[]>> segments = new ArrayList<>();
            for (Element seg : children(trk, "trkseg")) addSegment(segments, children(seg, "trkpt"), budget, skipped);
            addLine(lines, text(child(trk, "name")), segments, fileName);
        }
        for (Element rte : children(root, "rte")) {
            List<List<double[]>> segments = new ArrayList<>();
            addSegment(segments, children(rte, "rtept"), budget, skipped);
            addLine(lines, text(child(rte, "name")), segments, fileName);
        }
        return new Result(fileName, waypoints, lines, skipped[0]);
    }

    private static void addSegment(List<List<double[]>> segments, List<Element> points, int[] budget, int[] skipped) {
        List<double[]> segment = new ArrayList<>();
        for (Element point : points) {
            double[] at = coordinate(point);
            if (at == null || budget[0] <= 0) { skipped[0]++; continue; }
            segment.add(at); budget[0]--;
        }
        if (segment.size() >= 2) segments.add(segment); else skipped[0] += segment.size();
    }

    private static void addLine(List<Line> lines, String name, List<List<double[]>> segments, String fileName) {
        if (segments.isEmpty()) return;
        String label = !name.isEmpty() ? name : !fileName.isEmpty() ? fileName : "Imported route";
        lines.add(new Line(label, segments));
    }

    private static double[] coordinate(Element element) {
        try {
            double lat = Double.parseDouble(element.getAttribute("lat").trim());
            double lon = Double.parseDouble(element.getAttribute("lon").trim());
            if (!Double.isFinite(lat) || !Double.isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) return null;
            if (lat == 0 && lon == 0) return null;
            return new double[]{lat, lon};
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    static long time(String value) {
        if (value.isEmpty()) return 0L;
        try {
            String normalized = value.endsWith("Z") || value.matches(".*[+-]\\d\\d:?\\d\\d$") ? value : value + "Z";
            long millis = OffsetDateTime.parse(normalized).toInstant().toEpochMilli();
            return millis > 0L ? millis : 0L;
        } catch (RuntimeException invalid) {
            return 0L;
        }
    }

    private static String local(Node node) {
        String name = node.getLocalName();
        return name != null ? name : node.getNodeName();
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> out = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && name.equals(local(node))) out.add((Element) node);
        }
        return out;
    }

    private static Element child(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.get(0);
    }

    private static String text(Element element) {
        if (element == null) return "";
        String value = element.getTextContent();
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }
}
