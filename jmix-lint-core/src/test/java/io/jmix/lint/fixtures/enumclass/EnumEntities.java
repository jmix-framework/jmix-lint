package io.jmix.lint.fixtures.enumclass;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

import java.util.UUID;

enum PlainColor {
    RED
}

@JmixEntity
@Entity
class EnumOrder {
    @Id
    private UUID id;

    @Column(name = "STATUS")
    private OrderStatus status; // expect: JmixDeclaringEnumClass

    @Column(name = "STATUS_ID")
    private String statusId;

    @Enumerated(EnumType.STRING)
    @Column(name = "COLOR")
    private PlainColor color;
}
