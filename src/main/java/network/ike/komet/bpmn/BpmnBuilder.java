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
import dev.ikm.tinkar.terms.ConceptFacade;
import network.ike.docs.bpmn.BpmnStepKind;
import network.ike.komet.bpmn.BpmnElement.ConditionKind;
import org.eclipse.collections.api.factory.primitive.LongObjectMaps;
import org.eclipse.collections.api.map.primitive.MutableLongObjectMap;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Builds the tree of a process, the one way that code writes one. The parts are given in any
 * order, and the vertices are numbered in the order of the text: a party, then its lanes, and
 * under each step its ways out. A step's ways are therefore in the order in which they were given.
 *
 * <p>Each vertex gets a UUID that carries no identity, as from a reader of text. When the tree is
 * written to a knowledge base, {@link BpmnIdentityTable} gives each vertex the UUID that its
 * element identifier has there.
 *
 * <p>A builder refuses nothing: {@link BpmnExpression#check()} says what a tree lacks, so an
 * unfinished process can be stored and shown.
 */
public final class BpmnBuilder {

    private final Part whole;

    private BpmnBuilder(String identifier) {
        this.whole = new Part(ProcessConcept.PROCESS, identifier);
    }

    /**
     * Begins a process.
     *
     * @param identifier the process's element identifier, which is the anchor of its block
     * @return the builder
     */
    public static BpmnBuilder process(String identifier) {
        return new BpmnBuilder(identifier);
    }

    /**
     * Gives the process its words.
     *
     * @param name the words
     * @return this builder
     */
    public BpmnBuilder named(String name) {
        whole.named(name);
        return this;
    }

    /**
     * Adds a party.
     *
     * @param identifier the element identifier
     * @param name       the words drawn on the pool; empty when it has none
     * @return the party
     */
    public Part participant(String identifier, String name) {
        return whole.add(ProcessConcept.PARTICIPANT, identifier).named(name);
    }

    /**
     * The tree.
     *
     * @return the tree, its vertices numbered in the order of the text
     */
    public DiTreeEntity build() {
        DiTreeEntity.Builder tree = DiTreeEntity.builder();
        EntityVertex root = whole.vertex();
        tree.setRoot(root);
        whole.addParts(tree, root);
        return tree.build();
    }

    /**
     * The tree, read as a process.
     *
     * @return the process
     */
    public BpmnExpression expression() {
        return new BpmnExpression(build());
    }

    /** One element under construction. */
    public static final class Part {
        private final ProcessConcept meaning;
        private final MutableLongObjectMap<Object> properties = LongObjectMaps.mutable.empty();
        private final List<Part> parts = new ArrayList<>();

        private Part(ProcessConcept meaning, String identifier) {
            this.meaning = meaning;
            if (identifier != null) {
                set(ProcessConcept.ELEMENT_IDENTIFIER, identifier);
            }
        }

        private Part add(ProcessConcept meaning, String identifier) {
            Part part = new Part(meaning, identifier);
            parts.add(part);
            return part;
        }

        private Part set(ProcessConcept key, Object value) {
            properties.put(key.nid(), value);
            return this;
        }

        private Part setConcept(ProcessConcept key, long conceptNid) {
            return set(key, ConceptFacade.make(conceptNid));
        }

        /**
         * Gives the element its words: what is drawn on it, or the word of a way.
         *
         * @param name the words; an empty text gives none
         * @return this element
         */
        public Part named(String name) {
            return name == null || name.isEmpty() ? this : set(ProcessConcept.ELEMENT_NAME, name);
        }

        /**
         * Marks a party as the one that the process is told from.
         *
         * @return this party
         */
        public Part main() {
            return set(ProcessConcept.MAIN_PARTICIPANT, true);
        }

        /**
         * Adds a lane to a party.
         *
         * @param identifier the element identifier
         * @param name       the words drawn on the lane
         * @return the lane
         */
        public Part lane(String identifier, String name) {
            return add(ProcessConcept.LANE, identifier).named(name);
        }

        /**
         * Adds a step to a party or a lane.
         *
         * @param kind       the kind of step
         * @param identifier the element identifier
         * @param name       the words drawn on the step
         * @return the step
         */
        public Part step(BpmnStepKind kind, String identifier, String name) {
            Part step = add(StepKinds.meaning(kind), identifier).named(name)
                    .setConcept(ProcessConcept.ELEMENT_KIND, StepKinds.concept(kind).nid());
            return kind.message() ? step.setConcept(ProcessConcept.EVENT_TRIGGER, ProcessConcept.MESSAGE.nid()) : step;
        }

        /**
         * Names the concept that a step or a party is.
         *
         * @param conceptNid the concept
         * @return this element
         */
        public Part concept(long conceptNid) {
            return setConcept(ProcessConcept.CONCEPT_BINDING, conceptNid);
        }

        /**
         * Names the process that a party or a collapsed sub-process stands for.
         *
         * @param processNid the process concept
         * @return this element
         */
        public Part refersTo(long processNid) {
            return setConcept(ProcessConcept.REFERS_TO_PROCESS, processNid);
        }

        /**
         * Names the topic of the request that a step asks.
         *
         * @param topicNid the topic, a concept
         * @return this step
         */
        public Part request(long topicNid) {
            return setConcept(ProcessConcept.REQUEST_TOPIC, topicNid);
        }

        /**
         * Adds a way from a step to the next.
         *
         * @param identifier the flow's element identifier
         * @param target     the element identifier of the step it reaches
         * @return the way
         */
        public Part then(String identifier, String target) {
            return add(ProcessConcept.SEQUENCE_FLOW, identifier).set(ProcessConcept.FLOW_TARGET, target);
        }

        /**
         * Adds a message from a step or a party to another party.
         *
         * @param identifier the flow's element identifier
         * @param target     the element identifier of the step or the party it reaches
         * @return the message
         */
        public Part sends(String identifier, String target) {
            return add(ProcessConcept.MESSAGE_FLOW, identifier).set(ProcessConcept.FLOW_TARGET, target);
        }

        /**
         * Makes a way the one that is taken when the condition of no other way holds.
         *
         * @return this way
         */
        public Part otherwise() {
            return set(ProcessConcept.DEFAULT_FLOW, true);
        }

        /**
         * Gives a way the condition that the person who did the step chose it.
         *
         * @return this way
         */
        public Part ifChosen() {
            add(ProcessConcept.FLOW_CONDITION, null)
                    .setConcept(ProcessConcept.ELEMENT_KIND, ConditionKind.CHOSEN.concept().nid());
            return this;
        }

        /**
         * Gives a way the condition that a step has been done fewer times than a number.
         *
         * @param step  the element identifier of the step that is counted
         * @param limit the number
         * @return this way
         */
        public Part ifDoneFewerThan(String step, int limit) {
            add(ProcessConcept.FLOW_CONDITION, null)
                    .setConcept(ProcessConcept.ELEMENT_KIND, ConditionKind.DONE_FEWER_TIMES.concept().nid())
                    .set(ProcessConcept.COUNTED_ELEMENT, step).set(ProcessConcept.COUNT_LIMIT, limit);
            return this;
        }

        private EntityVertex vertex() {
            EntityVertex vertex = EntityVertex.make(UUID.randomUUID(), meaning.nid());
            vertex.setProperties(properties);
            return vertex;
        }

        private void addParts(DiTreeEntity.Builder tree, EntityVertex own) {
            for (Part part : parts) {
                EntityVertex vertex = part.vertex();
                tree.addEdge(vertex, own);
                part.addParts(tree, vertex);
            }
        }
    }
}
