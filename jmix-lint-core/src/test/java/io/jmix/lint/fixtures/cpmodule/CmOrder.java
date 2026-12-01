package io.jmix.lint.fixtures.cpmodule;

import com.vaadin.flow.component.Component;
import io.jmix.core.metamodel.annotation.JmixEntity;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.security.role.annotation.ResourceRole;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

// Classes of another module of the build, without an application class: the tests put them in a class directory
// on the classpath of the cpapp module.

@JmixEntity
@Entity(name = "cpm_Order")
@Table(name = "CPM_ORDER")
public class CmOrder {
    @Id
    UUID id;
}

@ResourceRole(name = "Module manager", code = "cpm-manager")
interface CmManagerRole {
}

class CmContactFragment extends Fragment<Component> {
}
