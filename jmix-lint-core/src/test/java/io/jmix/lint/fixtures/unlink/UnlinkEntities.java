package io.jmix.lint.fixtures.unlink;

import io.jmix.core.DeletePolicy;
import io.jmix.core.entity.annotation.OnDelete;
import io.jmix.core.entity.annotation.OnDeleteInverse;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@JmixEntity
@Entity
class UnlinkOrder {
    @Id
    private UUID id;

    @OnDelete(DeletePolicy.UNLINK)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CUSTOMER_ID")
    private UnlinkCustomer customer; // expect: JmixMandatoryAttributeUnlinkPolicy

    @NotNull
    @OnDeleteInverse(DeletePolicy.UNLINK)
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "INVOICE_ID")
    private UnlinkCustomer invoice; // expect: JmixMandatoryAttributeUnlinkPolicy

    @OnDelete(DeletePolicy.UNLINK)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPTIONAL_CUSTOMER_ID")
    private UnlinkCustomer optionalCustomer;

    @OnDelete(DeletePolicy.CASCADE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CASCADE_CUSTOMER_ID")
    private UnlinkCustomer cascadeCustomer;
}

@JmixEntity
@Entity
class UnlinkCustomer {
    @Id
    private UUID id;

    @NotNull
    @OnDelete(DeletePolicy.UNLINK)
    @OneToOne(mappedBy = "invoice", fetch = FetchType.LAZY)
    private UnlinkOrder order;
}
