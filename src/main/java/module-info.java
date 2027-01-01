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

/**
 * A process in the terms of BPMN as Komet stores it (IKE-Network/ike-issues#1522): the adaptor of
 * the stored tree, its builder, the rules of its vertices' identity, and the way to and from the
 * text of a {@code [bpmn]} block. That part needs no window. The package of the block kind draws a
 * process in an IKE Document.
 */
module network.ike.komet.bpmn {
    requires transitive dev.ikm.tinkar.common;
    requires transitive dev.ikm.tinkar.entity;
    requires transitive dev.ikm.tinkar.terms;
    requires transitive network.ike.docs.bpmn;
    requires org.eclipse.collections.api;
    // The block kind draws a process in an IKE Document; the package of the adaptor uses none of this.
    requires komet.stamped.document;
    requires javafx.controls;
    requires jfx.incubator.richtext;

    exports network.ike.komet.bpmn;

    provides dev.ikm.tinkar.entity.graph.VertexIdentityTable
            with network.ike.komet.bpmn.BpmnIdentityTable;
    provides network.ike.komet.document.StructuredBlockKind
            with network.ike.komet.bpmn.document.BpmnBlockKind;
}
