/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.DeclarationKind;
import com.qagent.domain.model.JavaTypeInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JavaParserTypeAnalyzerTest {

    private final JavaParserTypeAnalyzer analyzer = new JavaParserTypeAnalyzer();

    @Test
    void should_extract_package_annotations_and_methods_of_a_service() {
        String code = """
                package com.demo.service;

                import org.springframework.stereotype.Service;

                /** Uses the interface Foo in a comment: must not fool the analyzer. */
                @Service
                public class PriceService implements Pricing {
                    public int price(int x) {
                        return switch (x) { case 1 -> 10; default -> 0; };
                    }
                    abstract static class Inner { abstract void ignored(); }
                }
                """;

        JavaTypeInfo info = analyzer.analyze("src/main/java/com/demo/service/PriceService.java", code);

        assertThat(info.packageName()).isEqualTo("com.demo.service");
        assertThat(info.className()).isEqualTo("PriceService");
        assertThat(info.declaration()).isEqualTo(DeclarationKind.CLASS);
        assertThat(info.annotations()).containsExactly("Service");
        assertThat(info.supertypes()).containsExactly("Pricing");
        assertThat(info.concreteMethods()).isEqualTo(1);
        assertThat(info.springBootMain()).isFalse();
    }

    @Test
    void should_detect_spring_data_repository_interface() {
        String code = """
                package com.demo;
                public interface UserRepository extends org.springframework.data.jpa.repository.JpaRepository<User, Long> {
                    boolean existsByEmail(String email);
                }
                """;

        JavaTypeInfo info = analyzer.analyze("src/main/java/com/demo/UserRepository.java", code);

        assertThat(info.declaration()).isEqualTo(DeclarationKind.INTERFACE);
        assertThat(info.supertypes()).containsExactly("JpaRepository");
        assertThat(info.concreteMethods()).isZero();
    }

    @Test
    void should_count_default_methods_of_an_interface() {
        String code = """
                package com.demo;
                public interface Greeter {
                    String name();
                    default String greet() { return "Hello " + name(); }
                }
                """;

        assertThat(analyzer.analyze("Greeter.java", code).concreteMethods()).isEqualTo(1);
    }

    @Test
    void should_detect_spring_boot_main_class() {
        String code = """
                package com.demo;
                @org.springframework.boot.autoconfigure.SpringBootApplication
                public class App {
                    public static void main(String[] args) { SpringApplication.run(App.class, args); }
                }
                """;

        JavaTypeInfo info = analyzer.analyze("src/main/java/com/demo/App.java", code);

        assertThat(info.springBootMain()).isTrue();
        assertThat(info.annotations()).containsExactly("SpringBootApplication");
        assertThat(info.concreteMethods()).isZero();
    }

    @Test
    void should_parse_records_and_pick_the_type_named_like_the_file() {
        String code = """
                package com.demo;
                record Helper(int a) {}
                public record Money(long cents) {
                    public Money add(Money o) { return new Money(cents + o.cents); }
                }
                """;

        JavaTypeInfo info = analyzer.analyze("src/main/java/com/demo/Money.java", code);

        assertThat(info.className()).isEqualTo("Money");
        assertThat(info.declaration()).isEqualTo(DeclarationKind.RECORD);
        assertThat(info.concreteMethods()).isEqualTo(1);
    }

    @Test
    void should_fail_with_qagent_exception_when_code_does_not_parse() {
        assertThatThrownBy(() -> analyzer.analyze("Broken.java", "public class Broken {"))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("Broken.java");
    }
}
