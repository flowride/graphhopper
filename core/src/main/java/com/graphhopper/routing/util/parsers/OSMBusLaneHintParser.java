/*
 *  Licensed to GraphHopper GmbH under one or more contributor
 *  license agreements. See the NOTICE file distributed with this work for
 *  additional information regarding copyright ownership.
 *
 *  GraphHopper GmbH licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except in
 *  compliance with the License. You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.graphhopper.routing.util.parsers;

import com.graphhopper.reader.ReaderWay;
import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.EdgeIntAccess;
import com.graphhopper.storage.IntsRef;

import java.util.Map;
import java.util.Set;

/**
 * Sets bus_lane_hint to true when the way has tags indicating a bus/PSV lane or dedicated busway.
 * Handles both common OSM schemes documented for bus lanes: lane counts (lanes:bus/lanes:psv)
 * and lane-dependent access values (bus:lanes/psv:lanes), including directional variants.
 */
public class OSMBusLaneHintParser implements TagParser {

    private static final Set<String> BUS_LANE_COUNT_KEYS = Set.of(
            "lanes:bus", "lanes:bus:forward", "lanes:bus:backward",
            "lanes:psv", "lanes:psv:forward", "lanes:psv:backward");
    private static final Set<String> BUS_LANE_ACCESS_PREFIXES = Set.of("bus:lanes", "psv:lanes");
    private static final Set<String> BUSWAY_KEYS = Set.of("busway", "busway:left", "busway:right", "busway:both");
    private static final Set<String> BUSWAY_NEGATIVE_VALUES = Set.of("no", "none");
    private static final Set<String> POSITIVE_LANE_ACCESS_VALUES = Set.of("yes", "designated", "official", "permissive");

    private final BooleanEncodedValue busLaneHintEnc;

    public OSMBusLaneHintParser(BooleanEncodedValue busLaneHintEnc) {
        this.busLaneHintEnc = busLaneHintEnc;
    }

    @Override
    public void handleWayTags(int edgeId, EdgeIntAccess edgeIntAccess, ReaderWay way, IntsRef relationFlags) {
        boolean hint = hasBusLaneHint(way);
        if (hint)
            busLaneHintEnc.setBool(false, edgeId, edgeIntAccess, true);
    }

    static boolean hasBusLaneHint(ReaderWay way) {
        if ("busway".equals(way.getTag("highway")))
            return true;
        for (String key : BUS_LANE_COUNT_KEYS) {
            if (parsePositiveLaneCount(way.getTag(key)))
                return true;
        }
        for (Map.Entry<String, Object> tag : way.getTags().entrySet()) {
            if (!(tag.getValue() instanceof String))
                continue;
            String key = tag.getKey();
            String value = (String) tag.getValue();
            if (isLaneAccessKey(key) && hasPositiveLaneAccess(value))
                return true;
            if (BUSWAY_KEYS.contains(key) && !value.isBlank() && !BUSWAY_NEGATIVE_VALUES.contains(value))
                return true;
        }
        if ("yes".equals(way.getTag("psv")) && way.hasTag("highway"))
            return true;
        return "designated".equals(way.getTag("bus")) || "designated".equals(way.getTag("psv"));
    }

    private static boolean isLaneAccessKey(String key) {
        for (String prefix : BUS_LANE_ACCESS_PREFIXES) {
            if (key.equals(prefix) || key.startsWith(prefix + ":"))
                return true;
        }
        return false;
    }

    private static boolean parsePositiveLaneCount(String value) {
        if (value == null)
            return false;
        try {
            return Integer.parseInt(value.trim()) > 0;
        } catch (NumberFormatException exception) {
            // Some ways use lanes:bus with lane-dependent values even though bus:lanes would be cleaner.
            return hasPositiveLaneAccess(value);
        }
    }

    private static boolean hasPositiveLaneAccess(String value) {
        for (String laneValue : value.split("\\|")) {
            if (POSITIVE_LANE_ACCESS_VALUES.contains(laneValue.trim()))
                return true;
        }
        return false;
    }
}
