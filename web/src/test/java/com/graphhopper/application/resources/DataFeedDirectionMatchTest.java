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
package com.graphhopper.application.resources;

import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.DecimalEncodedValueImpl;
import com.graphhopper.routing.ev.SimpleBooleanEncodedValue;
import com.graphhopper.routing.util.EncodingManager;
import com.graphhopper.storage.BaseGraph;
import com.graphhopper.storage.NodeAccess;
import com.graphhopper.storage.RAMDirectory;
import com.graphhopper.storage.index.LocationIndex;
import com.graphhopper.storage.index.LocationIndexTree;
import com.graphhopper.util.EdgeIteratorState;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Direction-aware snapping of feed polylines: on divided roads the TomTom geometry may sit
 * closer to the opposite carriageway. The polyline direction must pick the matching side and
 * the matching direction on the matched edge.
 */
public class DataFeedDirectionMatchTest {

    private final BooleanEncodedValue accessEnc = new SimpleBooleanEncodedValue("car_access", true);
    private final EncodingManager em = EncodingManager.start()
            .add(accessEnc)
            .add(new DecimalEncodedValueImpl("car_average_speed", 5, 5, true))
            .build();

    /**
     * Deux chaussées à sens unique ~14 m l'une de l'autre :
     * <pre>
     *   B : n2(43.70013,7.400) -> n3(43.70013,7.401)   accès bwd seul → roulage vers l'ouest
     *   A : n0(43.70000,7.400) -> n1(43.70000,7.401)   accès fwd seul → roulage vers l'est
     * </pre>
     */
    private static final class DividedRoad {
        final BaseGraph graph;
        final LocationIndex index;
        final int eastboundEdge; // roule vers l'est (fwd)
        final int westboundEdge; // roule vers l'ouest (bwd de sa géométrie)

        DividedRoad(BooleanEncodedValue accessEnc, EncodingManager em) {
            graph = new BaseGraph.Builder(em).create();
            NodeAccess na = graph.getNodeAccess();
            na.setNode(0, 43.70000, 7.4000);
            na.setNode(1, 43.70000, 7.4010);
            na.setNode(2, 43.70013, 7.4000);
            na.setNode(3, 43.70013, 7.4010);
            EdgeIteratorState a = graph.edge(0, 1).setDistance(90);
            a.set(accessEnc, true, false); // sens unique vers l'est
            EdgeIteratorState b = graph.edge(2, 3).setDistance(90);
            b.set(accessEnc, false, true); // sens unique vers l'ouest
            eastboundEdge = a.getEdge();
            westboundEdge = b.getEdge();
            LocationIndexTree idx = new LocationIndexTree(graph, new RAMDirectory());
            index = idx.prepareIndex();
        }
    }

    private static List<List<Double>> points(double... lonLat) {
        // pairs (lon, lat)
        java.util.List<List<Double>> pts = new java.util.ArrayList<>();
        for (int i = 0; i < lonLat.length; i += 2)
            pts.add(Arrays.asList(lonLat[i], lonLat[i + 1]));
        return pts;
    }

    @Test
    public void eastboundPolylineMatchesEastboundCarriagewayEvenWhenCloserToOpposite() {
        DividedRoad road = new DividedRoad(accessEnc, em);
        // Polyline TomTom vers l'est, placée à ~3 m de la chaussée ouest (plus proche du mauvais côté)
        List<List<Double>> pts = points(7.4002, 43.70010, 7.4008, 43.70010);
        Map<Integer, boolean[]> matched =
                DataFeedResource.matchEdgesByDirection(road.index, accessEnc, pts);
        assertTrue(matched.containsKey(road.eastboundEdge), "la chaussée est doit être matchée");
        assertFalse(matched.containsKey(road.westboundEdge), "la chaussée ouest ne doit pas recevoir le trafic est");
        boolean[] dirs = matched.get(road.eastboundEdge);
        assertTrue(dirs[0] && !dirs[1], "seule la direction fwd (est) doit être écrite");
        road.graph.close();
    }

    @Test
    public void westboundPolylineMatchesWestboundCarriageway() {
        DividedRoad road = new DividedRoad(accessEnc, em);
        // Même géométrie mais ordre inversé → circulation vers l'ouest
        List<List<Double>> pts = points(7.4008, 43.70010, 7.4002, 43.70010);
        Map<Integer, boolean[]> matched =
                DataFeedResource.matchEdgesByDirection(road.index, accessEnc, pts);
        assertTrue(matched.containsKey(road.westboundEdge), "la chaussée ouest doit être matchée");
        assertFalse(matched.containsKey(road.eastboundEdge));
        boolean[] dirs = matched.get(road.westboundEdge);
        assertTrue(dirs[1] && !dirs[0], "seule la direction bwd (ouest) doit être écrite");
        road.graph.close();
    }

    @Test
    public void twoWayStreetWritesOnlyMatchingDirection() {
        BaseGraph graph = new BaseGraph.Builder(em).create();
        NodeAccess na = graph.getNodeAccess();
        na.setNode(0, 43.70000, 7.4000);
        na.setNode(1, 43.70000, 7.4010);
        EdgeIteratorState e = graph.edge(0, 1).setDistance(90);
        e.set(accessEnc, true, true); // double sens
        int edgeId = e.getEdge();
        LocationIndex index = new LocationIndexTree(graph, new RAMDirectory()).prepareIndex();

        Map<Integer, boolean[]> east =
                DataFeedResource.matchEdgesByDirection(index, accessEnc, points(7.4002, 43.70005, 7.4008, 43.70005));
        assertArrayEquals(new boolean[]{true, false}, east.get(edgeId));

        Map<Integer, boolean[]> west =
                DataFeedResource.matchEdgesByDirection(index, accessEnc, points(7.4008, 43.70005, 7.4002, 43.70005));
        assertArrayEquals(new boolean[]{false, true}, west.get(edgeId));
        graph.close();
    }

    @Test
    public void undeterminedHeadingFallsBackToAllAccessibleDirections() {
        BaseGraph graph = new BaseGraph.Builder(em).create();
        NodeAccess na = graph.getNodeAccess();
        na.setNode(0, 43.70000, 7.4000);
        na.setNode(1, 43.70000, 7.4010);
        EdgeIteratorState e = graph.edge(0, 1).setDistance(90);
        e.set(accessEnc, true, true);
        int edgeId = e.getEdge();
        LocationIndex index = new LocationIndexTree(graph, new RAMDirectory()).prepareIndex();

        // Un seul point → cap indéterminable → comportement historique (deux directions)
        Map<Integer, boolean[]> matched =
                DataFeedResource.matchEdgesByDirection(index, accessEnc, points(7.4005, 43.70005));
        assertArrayEquals(new boolean[]{true, true}, matched.get(edgeId));
        graph.close();
    }

    @Test
    public void angleDiffIsCircular() {
        assertEquals(20, DataFeedResource.angleDiffDeg(350, 10), 0.001);
        assertEquals(180, DataFeedResource.angleDiffDeg(0, 180), 0.001);
        assertEquals(0, DataFeedResource.angleDiffDeg(90, 450), 0.001);
        assertEquals(120, DataFeedResource.angleDiffDeg(90, 330), 0.001);
    }
}
