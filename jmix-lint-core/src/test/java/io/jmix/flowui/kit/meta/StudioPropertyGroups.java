package io.jmix.flowui.kit.meta;

/** Stub of the property groups of jmix-flowui-kit 3.x: interfaces that extend one another. */
public interface StudioPropertyGroups {

    @StudioPropertyGroup(properties = @StudioProperty(xmlAttribute = "id"))
    interface BaseComponent {
    }

    @StudioPropertyGroup(properties = @StudioProperty(xmlAttribute = "class", useAsInjectionType = true))
    interface FragmentComponent extends BaseComponent {
    }
}
