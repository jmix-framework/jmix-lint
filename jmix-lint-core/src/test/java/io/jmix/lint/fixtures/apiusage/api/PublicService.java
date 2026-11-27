package io.jmix.lint.fixtures.apiusage.api;

import io.jmix.core.annotation.Internal;

public class PublicService {
    // Only classes count: a member marked @Internal isn't checked, as in Studio
    @Internal
    public void internalMethod() {
    }
}
