package io.jmix.flowui.menu;

import io.jmix.flowui.xml.layout.support.IconLoaderSupport;

/** Test stub with the same name as the real type: since Jmix 2.8 it loads the icon elements of menus. */
public class MenuConfig {

    protected void loadIcon(Object element) {
        new IconLoaderSupport().loadIcon(element);
    }
}
