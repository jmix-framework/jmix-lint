package io.jmix.lint.fixtures.rowlevel;

import io.jmix.core.DataManager;
import io.jmix.lint.fixtures.grids.GrOrder;
import io.jmix.lint.fixtures.grids.GrOrderRepository;
import io.jmix.security.model.RowLevelBiPredicate;
import io.jmix.security.model.RowLevelPolicyAction;
import io.jmix.security.model.RowLevelPredicate;
import io.jmix.security.role.annotation.PredicateRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;
import org.springframework.context.ApplicationContext;

@RowLevelRole(name = "Orders", code = "rl-orders")
public interface RlOrderRole {

    @PredicateRowLevelPolicy(entityClass = GrOrder.class, actions = RowLevelPolicyAction.READ)
    default RowLevelBiPredicate<GrOrder, ApplicationContext> orderPredicate() {
        return (order, context) -> !context.getBean(DataManager.class).load(GrOrder.class).list().isEmpty(); // expect: JmixDataLoadInRowLevelPredicate
    }

    @PredicateRowLevelPolicy(entityClass = GrOrder.class, actions = RowLevelPolicyAction.UPDATE)
    default RowLevelPredicate<GrOrder> anonymousPredicate() {
        return new RowLevelPredicate<>() {
            @Override
            public boolean test(GrOrder order) {
                return repository().findById(order.id).isPresent(); // expect: JmixDataLoadInRowLevelPredicate
            }
        };
    }

    // Not reported: a write, and a method that isn't a policy
    @PredicateRowLevelPolicy(entityClass = GrOrder.class, actions = RowLevelPolicyAction.DELETE)
    default RowLevelPredicate<GrOrder> savingPredicate() {
        return order -> repository().save(order) != null;
    }

    default boolean helper(DataManager dataManager) {
        return dataManager.load(GrOrder.class).list().isEmpty();
    }

    GrOrderRepository repository();
}
