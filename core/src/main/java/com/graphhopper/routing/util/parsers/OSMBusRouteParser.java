/*
 *  Licensed to GraphHopper GmbH under one or more contributor
 *  license agreements. See the NOTICE file distributed with this work for
 *  additional information regarding copyright ownership.
 *
 *  GraphHopper GmbH licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except in
 *  compliance with the License.  You may obtain a copy of the License at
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

import com.graphhopper.reader.ReaderRelation;
import com.graphhopper.reader.ReaderWay;
import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.EdgeIntAccess;
import com.graphhopper.routing.ev.EncodedValue;
import com.graphhopper.routing.ev.IntEncodedValue;
import com.graphhopper.routing.ev.IntsRefEdgeIntAccess;
import com.graphhopper.routing.ev.SimpleBooleanEncodedValue;
import com.graphhopper.routing.ev.IntEncodedValueImpl;
import com.graphhopper.storage.IntsRef;

import java.util.Set;

import static com.graphhopper.routing.util.EncodingManager.getKey;

/**
 * Copies membership in OSM bus route relations (route=bus/trolleybus/coach/tram) onto the member
 * ways' edges, reproducing pfaedle's line matching. Besides the boolean bus_route flag, up to
 * four line-ref hash slots are stored per edge so that a query can prefer the corridor of one
 * specific line: the caller hashes its line identifier (e.g. the GTFS route_short_name) with
 * {@link #hashLineRef(String)} and compares it against bus_line_1..4 in a per-request custom
 * model. Collisions only cause an occasional undue boost, never a routing error.
 */
public class OSMBusRouteParser implements RelationTagParser {
    private static final Set<String> BUS_ROUTE_TYPES = Set.of("bus", "trolleybus", "coach", "tram");
    public static final int LINE_SLOT_COUNT = 4;

    private final BooleanEncodedValue busRouteEnc;
    private final IntEncodedValue[] lineSlotEncs;
    // used only for internal transformation from relations into edge flags
    private final BooleanEncodedValue transformerRouteRelEnc = new SimpleBooleanEncodedValue(getKey("bus", "route_relation"));
    private final IntEncodedValue[] transformerLineSlotEncs = new IntEncodedValue[LINE_SLOT_COUNT];

    public OSMBusRouteParser(BooleanEncodedValue busRouteEnc, IntEncodedValue[] lineSlotEncs, EncodedValue.InitializerConfig relConfig) {
        if (lineSlotEncs.length != LINE_SLOT_COUNT)
            throw new IllegalArgumentException("expected " + LINE_SLOT_COUNT + " line slot encoded values");
        this.busRouteEnc = busRouteEnc;
        this.lineSlotEncs = lineSlotEncs;
        this.transformerRouteRelEnc.init(relConfig);
        for (int i = 0; i < LINE_SLOT_COUNT; i++) {
            transformerLineSlotEncs[i] = new IntEncodedValueImpl(getKey("bus", "line_relation_" + (i + 1)), 8, false);
            transformerLineSlotEncs[i].init(relConfig);
        }
    }

    /**
     * Normalizes a line reference (OSM relation ref or GTFS route_short_name) to lowercase
     * alphanumerics so that cosmetic differences (spaces, dashes, case) do not break the match.
     */
    public static String normalizeLineRef(String ref) {
        if (ref == null)
            return "";
        StringBuilder sb = new StringBuilder(ref.length());
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (Character.isLetterOrDigit(c))
                sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    /**
     * Hashes a line reference into a bucket in [1, 254] (0 is reserved for empty slots).
     * Must stay simple enough to be reimplemented bit-exactly in the backend (java hashCode).
     */
    public static int hashLineRef(String ref) {
        String normalized = normalizeLineRef(ref);
        if (normalized.isEmpty())
            return 0;
        return (normalized.hashCode() & 0x7fffffff) % 254 + 1;
    }

    @Override
    public void handleRelationTags(IntsRef relFlags, ReaderRelation relation) {
        if (!relation.hasTag("type", "route"))
            return;
        String routeType = relation.getTag("route");
        if (routeType == null || !BUS_ROUTE_TYPES.contains(routeType))
            return;
        IntsRefEdgeIntAccess relIntAccess = new IntsRefEdgeIntAccess(relFlags);
        transformerRouteRelEnc.setBool(false, -1, relIntAccess, true);

        int hash = hashLineRef(relation.getTag("ref"));
        if (hash == 0)
            return;
        // store the hash in the first free slot, avoiding duplicates
        for (int i = 0; i < LINE_SLOT_COUNT; i++) {
            int existing = transformerLineSlotEncs[i].getInt(false, -1, relIntAccess);
            if (existing == hash)
                return;
            if (existing == 0) {
                transformerLineSlotEncs[i].setInt(false, -1, relIntAccess, hash);
                return;
            }
        }
        // all slots full: extra lines are dropped, the boolean flag still marks the corridor
    }

    @Override
    public void handleWayTags(int edgeId, EdgeIntAccess edgeIntAccess, ReaderWay way, IntsRef relationFlags) {
        IntsRefEdgeIntAccess relIntAccess = new IntsRefEdgeIntAccess(relationFlags);
        if (transformerRouteRelEnc.getBool(false, -1, relIntAccess))
            busRouteEnc.setBool(false, edgeId, edgeIntAccess, true);
        for (int i = 0; i < LINE_SLOT_COUNT; i++) {
            int hash = transformerLineSlotEncs[i].getInt(false, -1, relIntAccess);
            if (hash != 0 && lineSlotEncs[i] != null)
                lineSlotEncs[i].setInt(false, edgeId, edgeIntAccess, hash);
        }
    }
}
