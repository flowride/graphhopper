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
import com.graphhopper.routing.ev.IntsRefEdgeIntAccess;
import com.graphhopper.routing.ev.SimpleBooleanEncodedValue;
import com.graphhopper.storage.IntsRef;

import java.util.Set;

import static com.graphhopper.routing.util.EncodingManager.getKey;

/**
 * Copies membership in OSM bus route relations (route=bus/trolleybus/coach) onto the member
 * ways' edges. Reproduces the line matching of pfaedle generically: ways carrying any bus
 * route are known bus corridors and can be preferred when matching bus shapes.
 */
public class OSMBusRouteParser implements RelationTagParser {
    private static final Set<String> BUS_ROUTE_TYPES = Set.of("bus", "trolleybus", "coach");

    private final BooleanEncodedValue busRouteEnc;
    // used only for internal transformation from relations into edge flags
    private final BooleanEncodedValue transformerRouteRelEnc = new SimpleBooleanEncodedValue(getKey("bus", "route_relation"));

    public OSMBusRouteParser(BooleanEncodedValue busRouteEnc, EncodedValue.InitializerConfig relConfig) {
        this.busRouteEnc = busRouteEnc;
        this.transformerRouteRelEnc.init(relConfig);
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
    }

    @Override
    public void handleWayTags(int edgeId, EdgeIntAccess edgeIntAccess, ReaderWay way, IntsRef relationFlags) {
        IntsRefEdgeIntAccess relIntAccess = new IntsRefEdgeIntAccess(relationFlags);
        if (transformerRouteRelEnc.getBool(false, -1, relIntAccess))
            busRouteEnc.setBool(false, edgeId, edgeIntAccess, true);
    }
}
