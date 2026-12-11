package com.gabriel.eclipse.discordpresence;

import java.util.Locale;
import java.util.Map;

final class LanguageAssets {

    record Language(String key, String name) {
    }

    private static final Language DEFAULT = new Language("text", "Text");

    private static final Map<String, Language> BY_EXTENSION = Map.ofEntries(
            Map.entry("java", new Language("java", "Java")),
            Map.entry("py", new Language("python", "Python")),
            Map.entry("pyw", new Language("python", "Python")),
            Map.entry("js", new Language("js", "JavaScript")),
            Map.entry("mjs", new Language("js", "JavaScript")),
            Map.entry("cjs", new Language("js", "JavaScript")),
            Map.entry("jsx", new Language("js", "JavaScript")),
            Map.entry("ts", new Language("ts", "TypeScript")),
            Map.entry("tsx", new Language("ts", "TypeScript")),
            Map.entry("c", new Language("c", "C language")),
            Map.entry("h", new Language("c", "C language")),
            Map.entry("cpp", new Language("cpp", "C++")),
            Map.entry("cc", new Language("cpp", "C++")),
            Map.entry("cxx", new Language("cpp", "C++")),
            Map.entry("hpp", new Language("cpp", "C++")),
            Map.entry("hh", new Language("cpp", "C++")),
            Map.entry("cs", new Language("csharp", "C#")),
            Map.entry("go", new Language("go", "Go")),
            Map.entry("rs", new Language("rust", "Rust")),
            Map.entry("rb", new Language("ruby", "Ruby")),
            Map.entry("php", new Language("php", "PHP")),
            Map.entry("html", new Language("html5", "HTML")),
            Map.entry("htm", new Language("html5", "HTML")),
            Map.entry("css", new Language("css3", "CSS")),
            Map.entry("md", new Language("markdown", "Markdown")),
            Map.entry("markdown", new Language("markdown", "Markdown")),
            Map.entry("sh", new Language("terminal", "Shell")),
            Map.entry("bash", new Language("terminal", "Shell")),
            Map.entry("zsh", new Language("terminal", "Shell")),
            Map.entry("kt", new Language("kotlin", "Kotlin")),
            Map.entry("kts", new Language("kotlin", "Kotlin")),
            Map.entry("swift", new Language("swift", "Swift")),
            Map.entry("sql", new Language("database", "SQL")),
            Map.entry("gradle", new Language("gradle", "Gradle")),
            Map.entry("tex", new Language("bibtex", "LaTeX")),
            Map.entry("r", new Language("r", "R language")),
            Map.entry("lua", new Language("lua", "Lua")),
            Map.entry("dart", new Language("dart", "Dart")),
            Map.entry("scala", new Language("scala", "Scala")),
            Map.entry("groovy", new Language("groovy", "Groovy")),
            Map.entry("clj", new Language("clojure", "Clojure")),
            Map.entry("hs", new Language("haskell", "Haskell")),
            Map.entry("ml", new Language("ocaml", "OCaml")),
            Map.entry("mli", new Language("ocaml", "OCaml")),
            Map.entry("xml", new Language("text", "XML")),
            Map.entry("json", new Language("text", "JSON")),
            Map.entry("yml", new Language("text", "YAML")),
            Map.entry("yaml", new Language("text", "YAML")),
            Map.entry("toml", new Language("text", "TOML")),
            Map.entry("ini", new Language("text", "Config")),
            Map.entry("txt", new Language("text", "Text"))
    );

    private static final Map<String, Language> BY_FILE_NAME = Map.of(
            "dockerfile", new Language("docker", "Docker"),
            "makefile", new Language("cmake", "Makefile"),
            "cmakelists.txt", new Language("cmake", "CMake"),
            "pom.xml", new Language("text", "Maven")
    );

    private LanguageAssets() {
    }

    static Language forFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return DEFAULT;
        }

        Language byName = BY_FILE_NAME.get(fileName.toLowerCase(Locale.ROOT));
        if (byName != null) {
            return byName;
        }

        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return DEFAULT;
        }

        return BY_EXTENSION.getOrDefault(fileName.substring(dot + 1).toLowerCase(Locale.ROOT), DEFAULT);
    }
}
