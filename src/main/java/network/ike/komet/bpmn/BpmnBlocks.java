/*
 * Copyright © 2026 Knowledge Graphlet / IKE Network
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package network.ike.komet.bpmn;

import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.EntityVertex;
import network.ike.docs.bpmn.BpmnBounds;
import network.ike.docs.bpmn.BpmnConcept;
import network.ike.docs.bpmn.BpmnCondition;
import network.ike.docs.bpmn.BpmnFlowEnds;
import network.ike.docs.bpmn.BpmnLane;
import network.ike.docs.bpmn.BpmnLayout;
import network.ike.docs.bpmn.BpmnMessageFlow;
import network.ike.docs.bpmn.BpmnPath;
import network.ike.docs.bpmn.BpmnPoint;
import network.ike.docs.bpmn.BpmnPool;
import network.ike.docs.bpmn.BpmnProcess;
import network.ike.docs.bpmn.BpmnSequenceFlow;
import network.ike.docs.bpmn.BpmnShape;
import network.ike.docs.bpmn.BpmnStep;
import network.ike.komet.bpmn.BpmnElement.Bound;
import network.ike.komet.bpmn.BpmnElement.Holder;
import network.ike.komet.bpmn.BpmnElement.Participant;
import network.ike.komet.bpmn.BpmnElement.Sender;
import network.ike.komet.bpmn.BpmnElement.SequenceFlow;
import network.ike.komet.bpmn.BpmnElement.Step;
import org.eclipse.collections.api.factory.primitive.LongObjectMaps;
import org.eclipse.collections.api.map.primitive.MutableLongObjectMap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * A process and its drawing between the records that a {@code [bpmn]} block's text is read into
 * and the two trees that Komet stores.
 *
 * <p>The words of a sequence flow are its element name in the tree, and the condition that a
 * kernel reads is a vertex under the flow. Nothing of either side is dropped: a tree that is no
 * process, and a text that names a concept the knowledge base does not have, are refused.
 */
public final class BpmnBlocks {

    /** How the concepts that a text names are found in a knowledge base, and named again. */
    public interface Concepts {
        /**
         * The concept that a token names.
         *
         * @param token the token
         * @return the concept's nid; empty when the knowledge base has no such concept
         */
        OptionalLong nid(BpmnConcept token);

        /**
         * The token that names a concept.
         *
         * @param conceptNid the concept
         * @return the token
         */
        BpmnConcept token(long conceptNid);
    }

    private BpmnBlocks() {
    }

    // ── The process ─────────────────────────────────────────────────────────

    /**
     * The tree of a process.
     *
     * @param process  the process as the text has it
     * @param concepts what finds the concepts that the text names
     * @return the tree
     * @throws IllegalArgumentException if the text names a concept that is not found
     */
    public static DiTreeEntity tree(BpmnProcess process, Concepts concepts) {
        BpmnBuilder builder = BpmnBuilder.process(process.id()).named(process.concept().label());
        for (BpmnPool pool : process.pools()) {
            BpmnBuilder.Part party = builder.participant(pool.id(), pool.name());
            if (pool.main()) {
                party.main();
            }
            bind(party, pool.link(), pool.concept(), concepts);
            for (BpmnLane lane : pool.lanes()) {
                BpmnBuilder.Part division = party.lane(lane.id(), lane.name());
                lane.steps().forEach(step -> add(division, step, concepts));
            }
            pool.steps().forEach(step -> add(party, step, concepts));
            pool.sends().forEach(flow -> party.sends(flow.idFrom(pool.id()), flow.target()).named(flow.name()));
        }
        return builder.build();
    }

    private static void add(BpmnBuilder.Part holder, BpmnStep step, Concepts concepts) {
        BpmnBuilder.Part part = holder.step(step.kind(), step.id(), step.name());
        bind(part, step.link(), step.concept(), concepts);
        if (step.request() != null) {
            part.request(found(step.request(), concepts));
        }
        for (BpmnSequenceFlow flow : step.then()) {
            BpmnBuilder.Part way = part.then(flow.idFrom(step.id()), flow.target()).named(flow.condition());
            if (flow.otherwise()) {
                way.otherwise();
            }
            switch (flow.test()) {
                case null -> { }
                case BpmnCondition.Chosen chosen -> way.ifChosen();
                case BpmnCondition.DoneFewerTimes counted -> way.ifDoneFewerThan(counted.step(), counted.times());
            }
        }
        step.sends().forEach(flow -> part.sends(flow.idFrom(step.id()), flow.target()).named(flow.name()));
    }

    private static void bind(BpmnBuilder.Part part, BpmnConcept link, BpmnConcept concept, Concepts concepts) {
        if (link != null) {
            part.refersTo(found(link, concepts));
        }
        if (concept != null) {
            part.concept(found(concept, concepts));
        }
    }

    private static long found(BpmnConcept token, Concepts concepts) {
        return concepts.nid(token).orElseThrow(() ->
                new IllegalArgumentException("The knowledge base has no concept " + token.token()));
    }

    /**
     * The process as the text has it.
     *
     * @param tree     the process as Komet stores it
     * @param concept  the process concept, which the semantic is about and the tree does not name
     * @param concepts what names the concepts of the tree
     * @return the process
     * @throws IllegalArgumentException if the tree is no process
     */
    public static BpmnProcess process(BpmnExpression tree, BpmnConcept concept, Concepts concepts) {
        if (tree.check().notEmpty()) {
            throw new IllegalArgumentException("Not a process: " + tree.check().makeString("; "));
        }
        String identifier = tree.whole().orElseThrow().identifier();
        List<BpmnPool> pools = new ArrayList<>();
        for (Participant party : tree.participants()) {
            pools.add(new BpmnPool(party.identifier(), party.name(), party.main(), link(party, concepts),
                    concept(party, concepts),
                    party.lanes().collect(lane -> new BpmnLane(lane.identifier(), lane.name(), steps(lane, concepts))).castToList(),
                    steps(party, concepts), sends(party)));
        }
        return new BpmnProcess(new BpmnConcept(concept.key(), concept.label(), identifier), pools);
    }

    private static List<BpmnStep> steps(Holder holder, Concepts concepts) {
        return holder.steps().collect(step -> step(step, concepts)).castToList();
    }

    private static BpmnStep step(Step step, Concepts concepts) {
        OptionalLong topic = step.requestTopic();
        return new BpmnStep(step.identifier(), step.kind().orElseThrow(), step.name(), link(step, concepts),
                concept(step, concepts), topic.isPresent() ? concepts.token(topic.getAsLong()) : null, step.outgoing().collect(flow -> then(step, flow)).castToList(), sends(step));
    }

    private static BpmnSequenceFlow then(Step step, SequenceFlow flow) {
        BpmnCondition test = flow.condition().map(BpmnBlocks::condition).orElse(null);
        BpmnSequenceFlow plain = new BpmnSequenceFlow(null, flow.targetIdentifier(), flow.name(), flow.otherwise(), test);
        return plain.idFrom(step.identifier()).equals(flow.identifier()) ? plain
                : new BpmnSequenceFlow(flow.identifier(), flow.targetIdentifier(), flow.name(), flow.otherwise(), test);
    }

    private static BpmnCondition condition(BpmnElement.Condition condition) {
        return switch (condition.kind().orElseThrow()) {
            case CHOSEN -> new BpmnCondition.Chosen();
            case DONE_FEWER_TIMES -> new BpmnCondition.DoneFewerTimes(condition.countedElement(),
                    condition.countLimit().orElseThrow());
        };
    }

    private static List<BpmnMessageFlow> sends(Sender sender) {
        return sender.sends().collect(flow -> {
            BpmnMessageFlow plain = new BpmnMessageFlow(null, flow.targetIdentifier(), flow.name());
            return plain.idFrom(sender.identifier()).equals(flow.identifier()) ? plain
                    : new BpmnMessageFlow(flow.identifier(), flow.targetIdentifier(), flow.name());
        }).castToList();
    }

    private static BpmnConcept link(Bound bound, Concepts concepts) {
        OptionalLong nid = bound.refersTo();
        return nid.isPresent() ? concepts.token(nid.getAsLong()) : null;
    }

    private static BpmnConcept concept(Bound bound, Concepts concepts) {
        OptionalLong nid = bound.concept();
        return nid.isPresent() ? concepts.token(nid.getAsLong()) : null;
    }

    // ── The drawing ──────────────────────────────────────────────────────────

    /**
     * The tree of a drawing: a vertex for each element that the layout places, in the order of the
     * process.
     *
     * @param process the process that is drawn
     * @param layout  where its elements are drawn
     * @return the tree
     * @throws IllegalArgumentException if the layout places what is not in the process
     */
    public static DiTreeEntity layoutTree(BpmnProcess process, BpmnLayout layout) {
        DiTreeEntity.Builder tree = DiTreeEntity.builder();
        EntityVertex root = EntityVertex.make(UUID.randomUUID(), ProcessConcept.DIAGRAM_LAYOUT.nid());
        tree.setRoot(root);
        int[] placed = {0};
        eachElement(process, identifier -> {
            BpmnShape shape = layout.shapes().get(identifier);
            if (shape != null) {
                placed[0]++;
                place(tree, root, identifier, ProcessConcept.BOUNDS, numbers(shape.bounds()), shape.label());
            }
        }, (ends, identifier) -> {
            BpmnPath path = layout.flows().get(ends);
            if (path != null) {
                placed[0]++;
                place(tree, root, identifier, ProcessConcept.PATH, numbers(path.points()), path.label());
            }
        });
        if (placed[0] != layout.shapes().size() + layout.flows().size()) {
            throw new IllegalArgumentException("The layout places something that is not in the process");
        }
        return tree.build();
    }

    /**
     * Where the elements of a process are drawn.
     *
     * @param process the process that is drawn
     * @param tree    the drawing as Komet stores it
     * @return the layout; what the tree places and the process does not have is left out
     */
    public static BpmnLayout layout(BpmnProcess process, DiTreeEntity tree) {
        Map<String, EntityVertex> placed = new LinkedHashMap<>();
        for (EntityVertex vertex : tree.vertexMap()) {
            if (vertex.getMeaningNid() == ProcessConcept.PLACED_ELEMENT.nid()) {
                placed.put(vertex.propertyFast(ProcessConcept.ELEMENT_IDENTIFIER.nid()), vertex);
            }
        }
        Map<String, BpmnShape> shapes = new LinkedHashMap<>();
        Map<BpmnFlowEnds, BpmnPath> flows = new LinkedHashMap<>();
        eachElement(process, identifier -> {
            double[] bounds = numbers(placed.get(identifier), ProcessConcept.BOUNDS);
            if (bounds.length == 4) {
                shapes.put(identifier, new BpmnShape(rectangle(bounds), label(placed.get(identifier))));
            }
        }, (ends, identifier) -> {
            double[] path = numbers(placed.get(identifier), ProcessConcept.PATH);
            if (path.length > 0) {
                List<BpmnPoint> points = new ArrayList<>();
                for (int i = 0; i + 1 < path.length; i += 2) {
                    points.add(new BpmnPoint(path[i], path[i + 1]));
                }
                flows.put(ends, new BpmnPath(points, label(placed.get(identifier))));
            }
        });
        return new BpmnLayout(shapes, flows);
    }

    /** Every element that a layout can place, in the order of the process: the shapes, each followed by its flows. */
    private static void eachElement(BpmnProcess process, Consumer<String> shape,
                                    BiConsumer<BpmnFlowEnds, String> flow) {
        for (BpmnPool pool : process.pools()) {
            shape.accept(pool.id());
            pool.lanes().forEach(lane -> shape.accept(lane.id()));
            for (BpmnStep step : pool.allSteps()) {
                shape.accept(step.id());
                step.then().forEach(way -> flow.accept(BpmnFlowEnds.of(step.id(), way), way.idFrom(step.id())));
                step.sends().forEach(message -> flow.accept(BpmnFlowEnds.of(step.id(), message), message.idFrom(step.id())));
            }
            pool.sends().forEach(message -> flow.accept(BpmnFlowEnds.of(pool.id(), message), message.idFrom(pool.id())));
        }
    }

    private static void place(DiTreeEntity.Builder tree, EntityVertex root, String identifier, ProcessConcept key,
                              Object[] numbers, BpmnBounds label) {
        MutableLongObjectMap<Object> properties = LongObjectMaps.mutable.empty();
        properties.put(ProcessConcept.ELEMENT_IDENTIFIER.nid(), identifier);
        properties.put(key.nid(), numbers);
        if (label != null) {
            properties.put(ProcessConcept.LABEL_BOUNDS.nid(), numbers(label));
        }
        EntityVertex vertex = EntityVertex.make(UUID.randomUUID(), ProcessConcept.PLACED_ELEMENT.nid());
        vertex.setProperties(properties);
        tree.addEdge(vertex, root);
    }

    private static Object[] numbers(BpmnBounds bounds) {
        return new Object[]{(float) bounds.x(), (float) bounds.y(), (float) bounds.width(), (float) bounds.height()};
    }

    private static Object[] numbers(List<BpmnPoint> points) {
        Object[] numbers = new Object[points.size() * 2];
        for (int i = 0; i < points.size(); i++) {
            numbers[2 * i] = (float) points.get(i).x();
            numbers[2 * i + 1] = (float) points.get(i).y();
        }
        return numbers;
    }

    /** A list of numbers, each as the shortest decimal that names it, so that 120.3 is read as 120.3. */
    private static double[] numbers(EntityVertex vertex, ProcessConcept key) {
        Object value = vertex == null ? null : vertex.propertyFast(key.nid());
        if (!(value instanceof Object[] list)) {
            return new double[0];
        }
        double[] numbers = new double[list.length];
        for (int i = 0; i < list.length; i++) {
            numbers[i] = Double.parseDouble(list[i].toString());
        }
        return numbers;
    }

    private static BpmnBounds label(EntityVertex vertex) {
        double[] numbers = numbers(vertex, ProcessConcept.LABEL_BOUNDS);
        return numbers.length == 4 ? rectangle(numbers) : null;
    }

    private static BpmnBounds rectangle(double[] numbers) {
        return new BpmnBounds(numbers[0], numbers[1], numbers[2], numbers[3]);
    }
}
