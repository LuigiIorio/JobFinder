package io.github.luigiiorio.jobfinder.analysis;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One name for each programming language: every company writes it in its own way. A name that is not here stays as it is. */
final class LanguageName {

    private static final Map<String, String> NAMES = new HashMap<>();

    static {
        List.of("Java", "Kotlin", "Scala", "Groovy", "Clojure", "Python", "Ruby", "PHP", "Perl", "Rust", "C", "Swift", "Dart", "Elixir",
                "Erlang", "Haskell", "Lua", "R", "Solidity").forEach(LanguageName::add);
        add("Go", "golang", "go lang");
        add("JavaScript", "js", "nodejs", "node.js", "node js", "node", "ecmascript", "es6");
        add("TypeScript", "ts");
        add("C++", "cpp");
        add("C#", "csharp", "c sharp", ".net", "dotnet", ".net core", "asp.net");
        add("Objective-C", "objective c", "objc", "obj-c");
    }

    private LanguageName() {
    }

    private static void add(String name, String... others) {
        NAMES.put(key(name), name);
        for (String other : others) {
            NAMES.put(other, name);
        }
    }

    static String of(String name) {
        return NAMES.getOrDefault(key(name), name.strip());
    }

    private static String key(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }
}
