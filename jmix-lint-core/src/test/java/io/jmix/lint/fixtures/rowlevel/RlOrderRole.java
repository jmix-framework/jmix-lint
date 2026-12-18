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
