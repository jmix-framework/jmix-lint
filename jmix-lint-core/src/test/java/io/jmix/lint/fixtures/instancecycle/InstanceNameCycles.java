/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.jmix.lint.fixtures.instancecycle;

import io.jmix.core.metamodel.annotation.DependsOnProperties;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;

import java.util.List;

/** Two entities named after each other, as in Studio's test. */
@JmixEntity
@Entity(name = "ic_First")
class FirstEntity {
    @Id
    private Long id;

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    private SecondEntity second;
}

@JmixEntity
@Entity(name = "ic_Second")
class SecondEntity {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @InstanceName // expect: JmixInstanceNameCyclicReferences
    private FirstEntity first;
}

/** Named after its parent node. */
@JmixEntity
@Entity(name = "ic_TreeNode")
class TreeNode {
    @Id
    private Long id;

    private String name;

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    private TreeNode parent;
}

/** A method instance name: only the attribute that leads to the cycle is named, the path is ignored. */
@JmixEntity
@Entity(name = "ic_Leaf")
class Leaf {
    @Id
    private Long id;

    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    private TreeNode node;

    @ManyToOne(fetch = FetchType.LAZY)
    private Plain owner;

    @InstanceName
    @DependsOnProperties({"name", "node", "owner.name"}) // expect: JmixInstanceNameCyclicReferences
    public String getCaption() {
        return name;
    }
}

/** Instance names that end: no cycle. */
@JmixEntity
@Entity(name = "ic_Plain")
class Plain {
    @Id
    private Long id;

    @InstanceName
    private String name;
}

@JmixEntity
@Entity(name = "ic_PlainRef")
class PlainRef {
    @Id
    private Long id;

    @InstanceName
    @ManyToOne(fetch = FetchType.LAZY)
    private Plain plain;

    @ManyToOne(fetch = FetchType.LAZY)
    private PlainRef next;
}

/** A path through other entities' names is not a reference of this method's instance name. */
@JmixEntity
@Entity(name = "ic_PathOnly")
class PathOnly {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private TreeNode node;

    @InstanceName
    @DependsOnProperties({"node.name"})
    public String getCaption() {
        return "";
    }
}

/** The instance name is declared by the mapped superclass and inherited by the entity it refers to. */
@JmixEntity
@MappedSuperclass
abstract class Categorized {
    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    protected Category category;
}

@JmixEntity
@Entity(name = "ic_Category")
class Category extends Categorized {
    @Id
    private Long id;
}

/** A cycle through a collection. */
@JmixEntity
@Entity(name = "ic_Team")
class Team {
    @Id
    private Long id;

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @OneToMany(mappedBy = "team")
    private List<TeamMember> members;
}

@JmixEntity
@Entity(name = "ic_TeamMember")
class TeamMember {
    @Id
    private Long id;

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    private Team team;
}

/** A cycle through an embeddable, which fetches its _base plan. */
@JmixEntity
@Embeddable
class Capital {
    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @ManyToOne(fetch = FetchType.LAZY)
    private Country country;
}

@JmixEntity
@Entity(name = "ic_Country")
class Country {
    @Id
    private Long id;

    @InstanceName // expect: JmixInstanceNameCyclicReferences
    @Embedded
    private Capital capital;
}
