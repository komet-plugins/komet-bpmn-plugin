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

import dev.ikm.tinkar.entity.graph.VertexIdentityTable;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.IdentityRule;
import dev.ikm.tinkar.entity.graph.adaptor.axiom.IdentityRule.Successors;
import dev.ikm.tinkar.terms.ConceptFacade;
import org.eclipse.collections.api.factory.Lists;

import java.util.Optional;

/**
 * What keeps a vertex of a process the same vertex when the process is written again: its element
 * identifier. A step that is renamed, moved to another lane or made another kind of task, and a
 * flow that is turned to another step, keep their identity and so their history and their
 * comments.
 *
 * <p>A flow has at most one condition, so a condition needs no identifier of its own.
 */
public final class BpmnIdentityTable implements VertexIdentityTable {

    /** The meanings of the vertices of a process and of its drawing. */
    enum Meaning {
        PROCESS(ProcessConcept.PROCESS), PARTICIPANT(ProcessConcept.PARTICIPANT), LANE(ProcessConcept.LANE),
        ACTIVITY(ProcessConcept.ACTIVITY), EVENT(ProcessConcept.EVENT), GATEWAY(ProcessConcept.GATEWAY),
        SEQUENCE_FLOW(ProcessConcept.SEQUENCE_FLOW), MESSAGE_FLOW(ProcessConcept.MESSAGE_FLOW),
        FLOW_CONDITION(ProcessConcept.FLOW_CONDITION),
        DIAGRAM_LAYOUT(ProcessConcept.DIAGRAM_LAYOUT), PLACED_ELEMENT(ProcessConcept.PLACED_ELEMENT);

        private final ProcessConcept concept;

        Meaning(ProcessConcept concept) {
            this.concept = concept;
        }

        static Optional<Meaning> of(long meaningNid) {
            for (Meaning meaning : values()) {
                if (meaning.concept.nid() == meaningNid) {
                    return Optional.of(meaning);
                }
            }
            return Optional.empty();
        }
    }

    /** Makes the table; the store finds it as a service. */
    public BpmnIdentityTable() {
    }

    @Override
    public boolean covers(long meaningNid) {
        return Meaning.of(meaningNid).isPresent();
    }

    @Override
    public IdentityRule rule(long meaningNid) {
        return rule(Meaning.of(meaningNid)
                .orElseThrow(() -> new IllegalArgumentException("not a vertex of a process: " + meaningNid)));
    }

    /**
     * The rule for the vertices of one meaning.
     *
     * @param meaning the meaning
     * @return what identifies such a vertex, and how its children are matched
     */
    static IdentityRule rule(Meaning meaning) {
        return switch (meaning) {
            case PROCESS, PARTICIPANT, LANE, ACTIVITY, EVENT, GATEWAY ->
                    rule(Successors.OPERANDS, ProcessConcept.ELEMENT_IDENTIFIER);
            case SEQUENCE_FLOW, MESSAGE_FLOW -> rule(Successors.OPTIONAL, ProcessConcept.ELEMENT_IDENTIFIER);
            case FLOW_CONDITION -> rule(Successors.NONE);
            case DIAGRAM_LAYOUT -> rule(Successors.OPERANDS);
            case PLACED_ELEMENT -> rule(Successors.NONE, ProcessConcept.ELEMENT_IDENTIFIER);
        };
    }

    private static IdentityRule rule(Successors successors, ConceptFacade... identifying) {
        return new IdentityRule(successors, Lists.immutable.of(identifying));
    }

    @Override
    public String toString() {
        return "BpmnProcess";
    }
}
