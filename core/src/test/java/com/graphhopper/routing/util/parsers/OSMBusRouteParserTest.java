package com.graphhopper.routing.util.parsers;

import com.graphhopper.reader.ReaderRelation;
import com.graphhopper.reader.ReaderWay;
import com.graphhopper.routing.ev.ArrayEdgeIntAccess;
import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.BusRoute;
import com.graphhopper.routing.ev.EdgeIntAccess;
import com.graphhopper.routing.util.EncodingManager;
import com.graphhopper.routing.util.OSMParsers;
import com.graphhopper.storage.IntsRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OSMBusRouteParserTest {

    private static OSMParsers createParsers(BooleanEncodedValue busRouteEnc) {
        return new OSMParsers()
                .addRelationTagParser(relConfig -> new OSMBusRouteParser(busRouteEnc, relConfig));
    }

    private boolean edgeFlaggedBy(String routeType) {
        BooleanEncodedValue busRouteEnc = BusRoute.create();
        EncodingManager em = EncodingManager.start().add(busRouteEnc).build();
        OSMParsers osmParsers = createParsers(busRouteEnc);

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
        EncodingManager em = EncodingManager.start().add(busRouteEnc).build();
        OSMParsers osmParsers = createParsers(busRouteEnc);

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
        EncodingManager em = EncodingManager.start().add(busRouteEnc).build();
        OSMParsers osmParsers = createParsers(busRouteEnc);

        ReaderWay way = new ReaderWay(1);
        way.setTag("highway", "residential");
        EdgeIntAccess edgeIntAccess = ArrayEdgeIntAccess.createFromBytes(em.getBytesForFlags());
        osmParsers.handleWayTags(0, edgeIntAccess, way, osmParsers.createRelationFlags());
        assertFalse(busRouteEnc.getBool(false, 0, edgeIntAccess));
    }
}
