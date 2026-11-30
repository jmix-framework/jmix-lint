package io.jmix.lint.fixtures.rowlevel

import io.jmix.core.DataManager
import io.jmix.lint.fixtures.grids.GrOrder
import io.jmix.security.model.RowLevelBiPredicate
import io.jmix.security.model.RowLevelPolicyAction
import io.jmix.security.role.annotation.PredicateRowLevelPolicy
import io.jmix.security.role.annotation.RowLevelRole
import org.springframework.context.ApplicationContext

@RowLevelRole(name = "Customers", code = "rl-customers")
interface RlCustomerRoleKt {

    @PredicateRowLevelPolicy(entityClass = GrOrder::class, actions = [RowLevelPolicyAction.READ])
    fun customerPredicate(): RowLevelBiPredicate<GrOrder, ApplicationContext> =
        RowLevelBiPredicate { _, context -> context.getBean(DataManager::class.java).load(GrOrder::class.java).list().isNotEmpty() } // expect: JmixDataLoadInRowLevelPredicate

    // A lambda compiled to a class, as Kotlin before 2.0 compiles them: one that captures nothing is a singleton
    @PredicateRowLevelPolicy(entityClass = GrOrder::class, actions = [RowLevelPolicyAction.READ])
    fun classLambdaPredicate(): RowLevelBiPredicate<GrOrder, ApplicationContext> {
        val check = @JvmSerializableLambda { context: ApplicationContext ->
            context.getBean(DataManager::class.java).load(GrOrder::class.java).list().isEmpty() // expect: JmixDataLoadInRowLevelPredicate
        }
        return RowLevelBiPredicate { _, context -> check(context) }
    }
}
