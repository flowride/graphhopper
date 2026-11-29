package com.graphhopper.routing.util.parsers;

import com.graphhopper.reader.ReaderWay;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OSMBusLaneHintParserTest {

    @Test
    void laneCountSchemes() {
        assertTrue(busLaneHint("lanes:bus", "1"));
        assertTrue(busLaneHint("lanes:bus:forward", "1"));
        assertTrue(busLaneHint("lanes:psv", "1"));
        assertTrue(busLaneHint("lanes:psv:backward", "2"));
        assertTrue(busLaneHint("lanes:bus", "designated|yes"));
        assertFalse(busLaneHint("lanes:bus", "0"));
        assertFalse(busLaneHint("lanes:psv:forward", "0"));
    }

    @Test
    void laneAccessSchemes() {
        assertTrue(busLaneHint("bus:lanes", "yes|yes|designated"));
        assertTrue(busLaneHint("bus:lanes:backward", "no|designated"));
        assertTrue(busLaneHint("psv:lanes", "yes|no"));
        assertTrue(busLaneHint("psv:lanes:forward", "no|yes"));
        assertFalse(busLaneHint("bus:lanes", "no|no"));
        assertFalse(busLaneHint("psv:lanes:forward", "no|no"));
    }

    @Test
    void deprecatedBuswaySchemes() {
        assertTrue(busLaneHint("busway", "lane"));
        assertTrue(busLaneHint("busway", "opposite"));
        assertTrue(busLaneHint("busway", "opposite_lane"));
        assertTrue(busLaneHint("busway:left", "lane"));
        assertTrue(busLaneHint("busway:right", "lane"));
        assertTrue(busLaneHint("busway:right", "track"));
        assertTrue(busLaneHint("busway:both", "yes"));
        assertTrue(busLaneHint("busway", "track"));
        assertTrue(busLaneHint("busway", "designated"));
        assertFalse(busLaneHint("busway", "no"));
    }

    @Test
    void dedicatedBusInfrastructure() {
        ReaderWay way = new ReaderWay(0L);
        way.setTag("highway", "busway");
        assertTrue(OSMBusLaneHintParser.hasBusLaneHint(way));

        assertTrue(busLaneHint("bus", "designated"));
        assertTrue(busLaneHint("psv", "designated"));
        assertTrue(busLaneHint("psv", "yes"));
        assertFalse(busLaneHint("bus", "yes"));
    }

    @Test
    void ordinaryRoad() {
        ReaderWay way = new ReaderWay(0L);
        way.setTag("highway", "residential");
        assertFalse(OSMBusLaneHintParser.hasBusLaneHint(way));
    }

    private static boolean busLaneHint(String key, String value) {
        ReaderWay way = new ReaderWay(0L);
        way.setTag("highway", "residential");
        way.setTag(key, value);
        return OSMBusLaneHintParser.hasBusLaneHint(way);
    }
}
