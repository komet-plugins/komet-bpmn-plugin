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

import network.ike.docs.bpmn.BpmnStepKind;
import org.eclipse.collections.api.list.ImmutableList;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * One element of a process, as {@link BpmnExpression} reads it: a view of one vertex of the tree.
 */
public sealed interface BpmnElement {

    /**
     * The process the element is in.
     *
     * @return the process
     */
    BpmnExpression in();

    /**
     * The element's vertex.
     *
     * @return the index of the vertex in the tree
     */
    int vertexIndex();

    /**
     * The name by which the text, a flow and an execution record name the element.
     *
     * @return the element identifier; empty when the vertex has none, which is a finding
     */
    default String identifier() {
        return in().text(vertexIndex(), ProcessConcept.ELEMENT_IDENTIFIER).orElse("");
    }

    /**
     * The words drawn on the element, or the word of a way.
     *
     * @return the words; empty when it has none
     */
    default String name() {
        return in().text(vertexIndex(), ProcessConcept.ELEMENT_NAME).orElse("");
    }

    /** What contains steps: a participant or a lane. */
    sealed interface Holder extends BpmnElement {
        /**
         * The steps directly in this, in the order of the text.
         *
         * @return the steps
         */
        default ImmutableList<Step> steps() {
            return in().children(vertexIndex(), Step.class);
        }
    }

    /** What a flow can leave: a step, or a participant for a message. */
    sealed interface Sender extends BpmnElement {
        /**
         * The message flows that leave this, in the order of the text.
         *
         * @return the flows
         */
        default ImmutableList<MessageFlow> sends() {
            return in().children(vertexIndex(), MessageFlow.class);
        }
    }

    /** What may name a concept, and the process that it stands for. */
    sealed interface Bound extends BpmnElement {
        /**
         * The concept that the step or the party is.
         *
         * @return the concept's nid; empty when it has none
         */
        default OptionalLong concept() {
            return in().conceptProperty(vertexIndex(), ProcessConcept.CONCEPT_BINDING.nid());
        }

        /**
         * The process that this stands for, where that process has a diagram of its own.
         *
         * @return the process concept's nid; empty when this is no link
         */
        default OptionalLong refersTo() {
            return in().conceptProperty(vertexIndex(), ProcessConcept.REFERS_TO_PROCESS.nid());
        }
    }

    /**
     * The process: the root of the tree.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Whole(BpmnExpression in, int vertexIndex) implements BpmnElement {
    }

    /**
     * A party that takes part, drawn as a pool.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Participant(BpmnExpression in, int vertexIndex) implements Holder, Sender, Bound {
        /**
         * Whether this is the one pool that the process is told from.
         *
         * @return whether it is the main pool
         */
        public boolean main() {
            return in.flagProperty(vertexIndex, ProcessConcept.MAIN_PARTICIPANT.nid(), false);
        }

        /**
         * The lanes of the pool, in the order of the text.
         *
         * @return the lanes
         */
        public ImmutableList<Lane> lanes() {
            return in.children(vertexIndex, Lane.class);
        }
    }

    /**
     * A division of a pool.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Lane(BpmnExpression in, int vertexIndex) implements Holder {
    }

    /** A step of the process: an activity, an event or a gateway. */
    sealed interface Step extends Sender, Bound {
        /**
         * The kind of step.
         *
         * @return the kind; empty when the vertex names none that this reader knows
         */
        default Optional<BpmnStepKind> kind() {
            return StepKinds.of(this);
        }

        /**
         * The ways out of the step, in the order of the text.
         *
         * @return the sequence flows that leave it
         */
        default ImmutableList<SequenceFlow> outgoing() {
            return in().children(vertexIndex(), SequenceFlow.class);
        }

        /**
         * The ways into the step, in the order of the text.
         *
         * @return the sequence flows that reach it
         */
        default ImmutableList<SequenceFlow> incoming() {
            String own = identifier();
            return in().nodesOfType(SequenceFlow.class).select(flow -> flow.targetIdentifier().equals(own));
        }

        /**
         * The topic of the request that the step asks.
         *
         * @return the topic's nid; empty when the step asks none
         */
        default OptionalLong requestTopic() {
            return in().conceptProperty(vertexIndex(), ProcessConcept.REQUEST_TOPIC.nid());
        }

        /**
         * The lane the step is in.
         *
         * @return the lane; empty when the step is directly in its pool
         */
        default Optional<Lane> lane() {
            return in().parent(vertexIndex()).filter(Lane.class::isInstance).map(Lane.class::cast);
        }

        /**
         * The party the step belongs to.
         *
         * @return the participant; empty only in a tree that has a finding
         */
        default Optional<Participant> participant() {
            return in().participantOf(vertexIndex());
        }
    }

    /**
     * A step in which work is done.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Activity(BpmnExpression in, int vertexIndex) implements Step {
    }

    /**
     * Something that happens.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Event(BpmnExpression in, int vertexIndex) implements Step {
    }

    /**
     * A point where the way divides or joins.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Gateway(BpmnExpression in, int vertexIndex) implements Step {
    }

    /** A flow, which is under the element that it leaves. */
    sealed interface Flow extends BpmnElement {
        /**
         * The identifier of the element that the flow reaches.
         *
         * @return the identifier; empty when the vertex has none, which is a finding
         */
        default String targetIdentifier() {
            return in().text(vertexIndex(), ProcessConcept.FLOW_TARGET).orElse("");
        }

        /**
         * The element that the flow reaches.
         *
         * @return the element; empty when the process has none of that identifier
         */
        default Optional<BpmnElement> target() {
            return in().element(targetIdentifier());
        }

        /**
         * The element that the flow leaves.
         *
         * @return the element that contains the flow; empty only in a tree that has a finding
         */
        default Optional<BpmnElement> source() {
            return in().parent(vertexIndex());
        }
    }

    /**
     * The way from one step to the next.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record SequenceFlow(BpmnExpression in, int vertexIndex) implements Flow {
        /**
         * Whether this is the way taken when the condition of no other way holds.
         *
         * @return whether it is the default way
         */
        public boolean otherwise() {
            return in.flagProperty(vertexIndex, ProcessConcept.DEFAULT_FLOW.nid(), false);
        }

        /**
         * What a kernel reads to decide the way.
         *
         * @return the condition; empty when the flow has none
         */
        public Optional<Condition> condition() {
            return in.children(vertexIndex, Condition.class).getFirstOptional();
        }
    }

    /**
     * What one party sends to another.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record MessageFlow(BpmnExpression in, int vertexIndex) implements Flow {
    }

    /** How a condition is decided. */
    enum ConditionKind {
        /** It holds when the person who did the step chose this way. */
        CHOSEN(ProcessConcept.PERSON_CHOSE_THIS_WAY),
        /** It holds while a named step has been done fewer times than a number. */
        DONE_FEWER_TIMES(ProcessConcept.STEP_WAS_DONE_FEWER_TIMES_THAN);

        private final ProcessConcept concept;

        ConditionKind(ProcessConcept concept) {
            this.concept = concept;
        }

        /**
         * The concept that names the kind in a tree.
         *
         * @return the concept
         */
        public ProcessConcept concept() {
            return concept;
        }
    }

    /**
     * A condition that a kernel can decide.
     *
     * @param in          the process
     * @param vertexIndex the vertex
     */
    record Condition(BpmnExpression in, int vertexIndex) implements BpmnElement {
        /**
         * How the condition is decided.
         *
         * @return the kind; empty when the vertex names none that this reader knows
         */
        public Optional<ConditionKind> kind() {
            OptionalLong nid = in.conceptProperty(vertexIndex, ProcessConcept.ELEMENT_KIND.nid());
            if (nid.isPresent()) {
                for (ConditionKind kind : ConditionKind.values()) {
                    if (kind.concept.nid() == nid.getAsLong()) {
                        return Optional.of(kind);
                    }
                }
            }
            return Optional.empty();
        }

        /**
         * The step that is counted.
         *
         * @return its element identifier; empty when the condition counts none
         */
        public String countedElement() {
            return in.text(vertexIndex, ProcessConcept.COUNTED_ELEMENT).orElse("");
        }

        /**
         * The number that the count is compared with.
         *
         * @return the number; empty when the condition has none
         */
        public OptionalInt countLimit() {
            return in.wholeNumber(vertexIndex, ProcessConcept.COUNT_LIMIT);
        }
    }
}
