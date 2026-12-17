package io.jmix.flowui.xml.layout.support;

/** Test stub with the same name as the real type: since Jmix 2.3 it reads the provided attribute of data components. */
public class DataComponentsLoaderSupport {

    protected boolean checkProvided(boolean provided, Object hostDataHolder) {
        if (provided && hostDataHolder == null) {
            throw new IllegalStateException("Host data holder is null");
        }
        return provided;
    }
}
