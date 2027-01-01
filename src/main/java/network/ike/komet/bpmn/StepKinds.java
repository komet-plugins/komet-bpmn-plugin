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

import java.util.Optional;
import java.util.OptionalLong;

/** The kinds of step of the text, each with the concepts that name it in a tree. */
final class StepKinds {

    private StepKinds() {
    }

    /** The meaning of the vertex of a step of this kind: its family, which an edit never changes. */
    static ProcessConcept meaning(BpmnStepKind kind) {
        return switch (kind.family()) {
            case ACTIVITY -> ProcessConcept.ACTIVITY;
            case EVENT -> ProcessConcept.EVENT;
            case GATEWAY -> ProcessConcept.GATEWAY;
        };
    }

    /** The concept of the kind. */
    static ProcessConcept concept(BpmnStepKind kind) {
        return switch (kind) {
            case TASK -> ProcessConcept.TASK;
            case USER_TASK -> ProcessConcept.USER_TASK;
            case SEND_TASK -> ProcessConcept.SEND_TASK;
            case RECEIVE_TASK -> ProcessConcept.RECEIVE_TASK;
            case RULE_TASK -> ProcessConcept.BUSINESS_RULE_TASK;
            case SUBPROCESS -> ProcessConcept.COLLAPSED_SUB_PROCESS;
            case START, MESSAGE_START -> ProcessConcept.START_EVENT;
            case EVENT -> ProcessConcept.INTERMEDIATE_EVENT;
            case RECEIVE_EVENT -> ProcessConcept.INTERMEDIATE_CATCH_EVENT;
            case SEND_EVENT -> ProcessConcept.INTERMEDIATE_THROW_EVENT;
            case END, MESSAGE_END -> ProcessConcept.END_EVENT;
            case EXCLUSIVE -> ProcessConcept.EXCLUSIVE_GATEWAY;
            case PARALLEL -> ProcessConcept.PARALLEL_GATEWAY;
        };
    }

    /** The kind that a step's vertex names, by its meaning, its kind and whether a message triggers it. */
    static Optional<BpmnStepKind> of(BpmnElement.Step step) {
        BpmnExpression in = step.in();
        OptionalLong named = in.conceptProperty(step.vertexIndex(), ProcessConcept.ELEMENT_KIND.nid());
        if (named.isEmpty()) {
            return Optional.empty();
        }
        OptionalLong trigger = in.conceptProperty(step.vertexIndex(), ProcessConcept.EVENT_TRIGGER.nid());
        boolean message = trigger.isPresent() && trigger.getAsLong() == ProcessConcept.MESSAGE.nid();
        if (trigger.isPresent() && !message) {
            return Optional.empty();
        }
        long meaning = in.vertex(step.vertexIndex()).getMeaningNid();
        for (BpmnStepKind kind : BpmnStepKind.values()) {
            if (kind.message() == message && concept(kind).nid() == named.getAsLong() && meaning(kind).nid() == meaning) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
