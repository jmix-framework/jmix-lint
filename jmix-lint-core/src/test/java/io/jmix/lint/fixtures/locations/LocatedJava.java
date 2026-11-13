package io.jmix.lint.fixtures.locations;

import java.util.ArrayList;
import java.util.List;

/**
 * The class LocatedJava is mentioned here before its declaration,
 * and so is the field String comment, in the Javadoc.
 */
@SuppressWarnings("unused")
public class LocatedJava {

    public LocatedJava(String comment, int count) {
        this.comment = comment;
    }

    private String note, comment;

    public void save(String value) {
        List<String> list = new ArrayList<>();
        list.add(value);
    }

    public void save(String value, int count) {
        // save(value) in a comment
    }

    public static class Inner {
        void run() {
        }
    }
}
