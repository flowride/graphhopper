package com.graphhopper.routing.util.parsers;

import com.graphhopper.reader.ReaderRelation;
import com.graphhopper.reader.ReaderWay;
import com.graphhopper.routing.ev.ArrayEdgeIntAccess;
import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.BusRoute;
import com.graphhopper.routing.ev.EdgeIntAccess;
import com.graphhopper.routing.ev.IntEncodedValue;
import com.graphhopper.routing.ev.IntEncodedValueImpl;
import com.graphhopper.routing.util.EncodingManager;
import com.graphhopper.routing.util.OSMParsers;
import com.graphhopper.storage.IntsRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OSMBusRouteParserTest {

    private static EncodingManager emWithSlots(BooleanEncodedValue busRouteEnc) {
        EncodingManager.Builder builder = EncodingManager.start().add(busRouteEnc);
        for (int i = 1; i <= OSMBusRouteParser.LINE_SLOT_COUNT; i++)
            builder.add(new IntEncodedValueImpl("bus_line_" + i, 8, false));
        return builder.build();
    }

    private static OSMParsers createParsers(BooleanEncodedValue busRouteEnc, EncodingManager em) {
        IntEncodedValue[] slots = new IntEncodedValue[OSMBusRouteParser.LINE_SLOT_COUNT];
        for (int i = 0; i < slots.length; i++)
            slots[i] = em.getIntEncodedValue("bus_line_" + (i + 1));
        return new OSMParsers()
                .addRelationTagParser(relConfig -> new OSMBusRouteParser(busRouteEnc, slots, relConfig));
    }

    private boolean edgeFlaggedBy(String routeType) {
        BooleanEncodedValue busRouteEnc = BusRoute.create();
        EncodingManager em = emWithSlots(busRouteEnc);
        OSMParsers osmParsers = createParsers(busRouteEnc, em);

        ReaderRelation rel = new ReaderRelation(1);
        rel.setTag("type", "route");
        if (routeType != null)
            rel.setTag("route", routeType);
        IntsRef relFlags = osmParsers.createRelationFlags();
        relFlags = osmParsers.handleRelationTags(rel, relFlags);

        ReaderWay way = new ReaderWay(1);
        way.setTag("highway", "residential");
        EdgeIntAccess edgeIntAccess = ArrayEdgeIntAccess.createFromBytes(em.getBytesForFlags());
        osmParsers.handleWayTags(0, edgeIntAccess, way, relFlags);
        return busRouteEnc.getBool(false, 0, edgeIntAccess);
    }

    @Test
    void busRelationFlagsEdge() {
        assertTrue(edgeFlaggedBy("bus"));
        assertTrue(edgeFlaggedBy("trolleybus"));
        assertTrue(edgeFlaggedBy("coach"));
    }

    @Test
    void nonBusRelationsIgnored() {
        assertFalse(edgeFlaggedBy("hiking"));
        assertFalse(edgeFlaggedBy("bicycle"));
        assertFalse(edgeFlaggedBy("train"));
        assertFalse(edgeFlaggedBy(null));
    }

    @Test
    void nonRouteRelationIgnored() {
        BooleanEncodedValue busRouteEnc = BusRoute.create();
        EncodingManager em = emWithSlots(busRouteEnc);
        OSMParsers osmParsers = createParsers(busRouteEnc, em);

        // route=bus but missing/incorrect type=route must not flag
        ReaderRelation rel = new ReaderRelation(1);
        rel.setTag("type", "multipolygon");
        rel.setTag("route", "bus");
        IntsRef relFlags = osmParsers.createRelationFlags();
        relFlags = osmParsers.handleRelationTags(rel, relFlags);

        ReaderWay way = new ReaderWay(1);
        way.setTag("highway", "residential");
        EdgeIntAccess edgeIntAccess = ArrayEdgeIntAccess.createFromBytes(em.getBytesForFlags());
        osmParsers.handleWayTags(0, edgeIntAccess, way, relFlags);
        assertFalse(busRouteEnc.getBool(false, 0, edgeIntAccess));
    }

    @Test
    void wayWithoutRelationStaysUnflagged() {
        BooleanEncodedValue busRouteEnc = BusRoute.create();
        EncodingManager em = emWithSlots(busRouteEnc);
        OSMParsers osmParsers = createParsers(busRouteEnc, em);

        ReaderWay way = new ReaderWay(1);
        way.setTag("highway", "residential");
        EdgeIntAccess edgeIntAccess = ArrayEdgeIntAccess.createFromBytes(em.getBytesForFlags());
        osmParsers.handleWayTags(0, edgeIntAccess, way, osmParsers.createRelationFlags());
        assertFalse(busRouteEnc.getBool(false, 0, edgeIntAccess));
    }

    @Test
    void lineRefNormalizationAndHash() {
        assertEquals("75c", OSMBusRouteParser.normalizeLineRef(" 75-C "));
        assertEquals("75c", OSMBusRouteParser.normalizeLineRef("75c"));
        assertEquals("", OSMBusRouteParser.normalizeLineRef(null));
        assertEquals(0, OSMBusRouteParser.hashLineRef(null));
        assertEquals(0, OSMBusRouteParser.hashLineRef("---"));
        int h = OSMBusRouteParser.hashLineRef("75-C");
        assertTrue(h >= 1 && h <= 254);
        assertEquals(h, OSMBusRouteParser.hashLineRef("75c"));
    }

    @Test
    void lineHashSlotsCopiedToEdge() {
        BooleanEncodedValue busRouteEnc = BusRoute.create();
        EncodingManager em = emWithSlots(busRouteEnc);
        OSMParsers osmParsers = createParsers(busRouteEnc, em);

        ReaderRelation rel = new ReaderRelation(1);
        rel.setTag("type", "route");
        rel.setTag("route", "bus");
        rel.setTag("ref", "75");
        IntsRef relFlags = osmParsers.createRelationFlags();
        relFlags = osmParsers.handleRelationTags(rel, relFlags);
        // une seconde ligne sur la meme way
        ReaderRelation rel2 = new ReaderRelation(2);
        rel2.setTag("type", "route");
        rel2.setTag("route", "bus");
        rel2.setTag("ref", "64");
        relFlags = osmParsers.handleRelationTags(rel2, relFlags);

        ReaderWay way = new ReaderWay(1);
        way.setTag("highway", "residential");
        EdgeIntAccess edgeIntAccess = ArrayEdgeIntAccess.createFromBytes(em.getBytesForFlags());
        osmParsers.handleWayTags(0, edgeIntAccess, way, relFlags);

        IntEncodedValue slot1 = em.getIntEncodedValue("bus_line_1");
        IntEncodedValue slot2 = em.getIntEncodedValue("bus_line_2");
        assertEquals(OSMBusRouteParser.hashLineRef("75"), slot1.getInt(false, 0, edgeIntAccess));
        assertEquals(OSMBusRouteParser.hashLineRef("64"), slot2.getInt(false, 0, edgeIntAccess));
    }
}
