package com.krizaka.test.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.PackageMatcher;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.elements.ClassesShouldConjunction;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Where the layers of a module are, and what each may never import: the layer table of the org's
 * architecture standard ({@code krizaka/.github}, {@code docs/standards/architecture.md}).
 *
 * <p>A module gives its layers to the standard, or says why it has none:
 *
 * <pre>{@code
 * Layers.usual().without("it answers no request", Layer.ENTRY);
 * Layers.usual().at(Layer.ENTRY, "..web..");
 * Layers.none("a library of wire records");
 * }</pre>
 *
 * <p>A place is an ArchUnit package pattern; one that starts with {@code ..} is read under the
 * module's base package. In a place of {@link Layer#ADAPTERS}, {@code (*)} is the folder that names
 * one adapter; a place without it is one adapter. A package in two places belongs to the last
 * {@link Layer} that has it: {@code domain.ports} holds ports, {@code adapter.rest} is an entry.
 *
 * <p>A place that matches no class fails, since a rule that reads nothing protects nothing; {@link
 * #without} says why a layer is empty, and keeps watch on its place.
 */
public final class Layers {

  /** The layers, each after those its places may lie in. */
  public enum Layer {
    /** The business: no framework, database, HTTP or environment, and no adapter. */
    DOMAIN("..domain.."),
    /** The services: no adapter, SQL or web type. */
    APPLICATION("..application.."),
    /** What the business asks of the outside: no adapter. */
    PORTS("..domain.port..", "..domain.ports.."),
    /** The clients, the messaging: no route, nor the inside of another adapter. */
    ADAPTERS("..infrastructure.adapter.(*).."),
    /** The adapter that holds the SQL, one wherever its places are: as the others. */
    PERSISTENCE("..infrastructure.adapter.persistence.."),
    /** The controllers, the jobs: no SQL, no persistence adapter. */
    ENTRY("..infrastructure.adapter.rest..", "..infrastructure.adapter.schedule..");

    private final List<String> usualPlaces;

    Layer(String... usualPlaces) {
      this.usualPlaces = List.of(usualPlaces);
    }
  }

  private static final String[] SQL = {
    "java.sql..",
    "javax.sql..",
    "jakarta.persistence..",
    "org.hibernate..",
    "org.jooq..",
    "org.springframework.jdbc..",
    "org.springframework.data.jdbc..",
    "org.springframework.data.jpa..",
    "org.springframework.data.repository.."
  };
  private static final String[] WEB = {
    "jakarta.servlet..",
    "jakarta.ws.rs..",
    "org.springframework.http..",
    "org.springframework.web.."
  };
  private static final String[] FRAMEWORK = {"org.springframework..", "java.net.http.."};

  private final Map<Layer, List<String>> declared;
  private final Map<Layer, String> empty;
  private final boolean layered;

  private Layers(Map<Layer, List<String>> declared, Map<Layer, String> empty, boolean layered) {
    this.declared = declared;
    this.empty = empty;
    this.layered = layered;
  }

  /**
   * The layers under the family's usual names.
   *
   * @return the layers, to adjust with {@link #at} and {@link #without}
   */
  public static Layers usual() {
    return new Layers(Map.of(), Map.of(), true);
  }

  /**
   * A module that has no layers.
   *
   * @param reason why, for the next reader
   * @return no layers
   */
  public static Layers none(String reason) {
    requireReason(reason);
    return undeclared();
  }

  /** A module that says nothing yet: nothing is checked. */
  static Layers undeclared() {
    return new Layers(Map.of(), Map.of(), false);
  }

  /**
   * These layers, one of them elsewhere than its usual place.
   *
   * @param layer the layer
   * @param places its package patterns; each must match a class
   * @return the new layers
   */
  public Layers at(Layer layer, String... places) {
    if (places.length == 0) {
      throw new IllegalArgumentException(
          layer + " has no place: use without(reason, " + layer + ")");
    }
    Map<Layer, List<String>> next = new EnumMap<>(Layer.class);
    next.putAll(declared);
    next.put(layer, List.of(places));
    return new Layers(next, empty, layered);
  }

  /**
   * These layers, some of them empty on purpose. Their places stay watched.
   *
   * @param reason why they are empty
   * @param layers the empty layers
   * @return the new layers
   */
  public Layers without(String reason, Layer... layers) {
    requireReason(reason);
    Map<Layer, String> next = new EnumMap<>(Layer.class);
    next.putAll(empty);
    for (Layer layer : layers) {
      next.put(layer, reason);
    }
    return new Layers(declared, next, layered);
  }

  private static void requireReason(String reason) {
    if (reason.isBlank()) {
      throw new IllegalArgumentException("an absent layer takes the reason it is absent");
    }
  }

  /** What to say of the places that match no class; empty when each matches or is said empty. */
  Optional<String> unmatched(JavaClasses classes, String modulePackage) {
    if (!layered) {
      return Optional.empty();
    }
    List<String> missing = new ArrayList<>();
    for (Layer layer : Layer.values()) {
      if (!empty.containsKey(layer)) {
        List<String> places = places(layer);
        List<String> silent =
            places.stream()
                .filter(place -> classes.stream().noneMatch(c -> in(place, modulePackage, c)))
                .toList();
        // one usual name is enough; each declared place must match
        if (declared.containsKey(layer) ? !silent.isEmpty() : (silent.size() == places.size())) {
          missing.add(layer + " " + String.join(", ", silent));
        }
      }
    }
    return missing.isEmpty()
        ? Optional.empty()
        : Optional.of(
            "no class in "
                + String.join("; ", missing)
                + ": give the place with at(layer, place), or say why the layer is empty with"
                + " without(reason, layer)");
  }

  /** The rows of the table, as one rule. */
  Optional<ArchRule> rule(String modulePackage) {
    if (!layered) {
      return Optional.empty();
    }
    DescribedPredicate<JavaClass> adapters =
        in(modulePackage, Layer.ADAPTERS, Layer.PERSISTENCE, Layer.ENTRY);
    DescribedPredicate<JavaClass> persistence = in(modulePackage, Layer.PERSISTENCE);
    DescribedPredicate<JavaClass> entry = in(modulePackage, Layer.ENTRY);
    DescribedPredicate<JavaClass> outgoing = in(modulePackage, Layer.ADAPTERS, Layer.PERSISTENCE);
    return Optional.of(
        CompositeArchRule.of(
                List.of(
                    never(
                            in(modulePackage, Layer.DOMAIN),
                            packages(FRAMEWORK, SQL, WEB).or(adapters))
                        .because("the domain is the language and value types only"),
                    never(in(modulePackage, Layer.APPLICATION), packages(SQL, WEB).or(adapters))
                        .because("a service asks a port, never SQL, the web or an adapter"),
                    never(in(modulePackage, Layer.PORTS), adapters)
                        .because("a port speaks the domain, never an adapter"),
                    never(outgoing, entry).because("an adapter knows no route"),
                    noClasses()
                        .that(outgoing)
                        .should(reachInsideAnotherAdapter(modulePackage))
                        .because("what lies in an adapter's sub-packages is its own"),
                    never(entry, packages(SQL).or(persistence))
                        .because("a controller or a job calls the application")))
            .as("the layers keep to what the standard lets them import")
            .allowEmptyShould(true));
  }

  private static ClassesShouldConjunction never(
      DescribedPredicate<JavaClass> layer, DescribedPredicate<JavaClass> target) {
    return noClasses().that(layer).should().dependOnClassesThat(target);
  }

  private static DescribedPredicate<JavaClass> packages(String[]... groups) {
    return JavaClass.Predicates.resideInAnyPackage(
        Stream.of(groups).flatMap(Stream::of).toArray(String[]::new));
  }

  private ArchCondition<JavaClass> reachInsideAnotherAdapter(String modulePackage) {
    return new ArchCondition<>("reach inside another adapter") {
      @Override
      public void check(JavaClass item, ConditionEvents events) {
        Optional<Adapter> own = adapterOf(item, modulePackage);
        for (Dependency dependency : item.getDirectDependenciesFromSelf()) {
          Optional<Adapter> other = adapterOf(dependency.getTargetClass(), modulePackage);
          if (other.filter(Adapter::inside).isPresent()
              && !own.map(Adapter::name).equals(other.map(Adapter::name))) {
            events.add(SimpleConditionEvent.satisfied(item, dependency.getDescription()));
          }
        }
      }
    };
  }

  /**
   * The adapter a class belongs to.
   *
   * @param name its root package; the persistence is one adapter, wherever its places are
   * @param inside whether the class lies under that root, not in it
   */
  private record Adapter(String name, boolean inside) {}

  private Optional<Adapter> adapterOf(JavaClass type, String modulePackage) {
    Optional<Layer> layer =
        layerOf(type, modulePackage)
            .filter(found -> found == Layer.ADAPTERS || found == Layer.PERSISTENCE);
    if (layer.isEmpty()) {
      return Optional.empty();
    }
    String own = type.getPackageName();
    String root =
        places(layer.get()).stream()
            .filter(place -> in(place, modulePackage, type))
            .findFirst()
            .map(place -> root(place, modulePackage, own))
            .orElse(own);
    String name = layer.get() == Layer.PERSISTENCE ? Layer.PERSISTENCE.name() : root;
    return Optional.of(new Adapter(name, !root.equals(own)));
  }

  /** The shortest package above {@code own} that the place names, its last {@code ..} apart. */
  private static String root(String place, String modulePackage, String own) {
    PackageMatcher named =
        matcher(
            place.endsWith("..") ? place.substring(0, place.length() - 2) : place, modulePackage);
    for (int dot = own.indexOf('.'); dot > 0; dot = own.indexOf('.', dot + 1)) {
      if (named.matches(own.substring(0, dot))) {
        return own.substring(0, dot);
      }
    }
    return own;
  }

  private DescribedPredicate<JavaClass> in(String modulePackage, Layer... layers) {
    List<Layer> wanted = List.of(layers);
    return DescribedPredicate.describe(
        "in " + wanted, type -> layerOf(type, modulePackage).filter(wanted::contains).isPresent());
  }

  private Optional<Layer> layerOf(JavaClass type, String modulePackage) {
    return Stream.of(Layer.values())
        .filter(layer -> places(layer).stream().anyMatch(place -> in(place, modulePackage, type)))
        .reduce((first, last) -> last);
  }

  private List<String> places(Layer layer) {
    return declared.getOrDefault(layer, layer.usualPlaces);
  }

  private static boolean in(String place, String modulePackage, JavaClass type) {
    return matcher(place, modulePackage).matches(type.getPackageName());
  }

  private static PackageMatcher matcher(String place, String modulePackage) {
    return PackageMatcher.of(place.startsWith("..") ? (modulePackage + place) : place);
  }
}
