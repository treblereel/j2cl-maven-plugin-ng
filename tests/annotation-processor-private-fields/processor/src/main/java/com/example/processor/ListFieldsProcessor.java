package com.example.processor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;

/**
 * For a type annotated with {@code @ListFields({A.class, B.class})}, generates {@code <Type>_Fields} with
 * {@code of(String className)}, which returns the instance field names of that class, private ones included,
 * sorted and comma separated. Under the J2CL plugin, the classes come from Turbine headers of other modules.
 */
@SupportedAnnotationTypes("com.example.app.ListFields")
public class ListFieldsProcessor extends AbstractProcessor {

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (TypeElement annotation : annotations) {
            for (Element annotated : roundEnv.getElementsAnnotatedWith(annotation)) {
                generate((TypeElement) annotated, annotation);
            }
        }
        return true;
    }

    private void generate(TypeElement annotated, TypeElement annotation) {
        String pkg = processingEnv.getElementUtils().getPackageOf(annotated).getQualifiedName().toString();
        String name = annotated.getSimpleName() + "_Fields";
        StringBuilder cases = new StringBuilder();
        for (TypeMirror type : classes(annotated, annotation)) {
            TypeElement element = (TypeElement) ((DeclaredType) type).asElement();
            String fields = ElementFilter.fieldsIn(element.getEnclosedElements()).stream()
                    .filter(f -> f.getKind() == ElementKind.FIELD && !f.getModifiers().contains(Modifier.STATIC))
                    .map(f -> f.getSimpleName().toString())
                    .sorted()
                    .collect(Collectors.joining(","));
            cases.append("            case \"").append(element.getQualifiedName()).append("\": return \"")
                    .append(fields).append("\";\n");
        }
        try (Writer out = processingEnv.getFiler().createSourceFile(pkg + "." + name, annotated).openWriter()) {
            out.write("package " + pkg + ";\n\n"
                    + "public final class " + name + " {\n"
                    + "    private " + name + "() {\n    }\n\n"
                    + "    public static String of(String className) {\n"
                    + "        switch (className) {\n"
                    + cases
                    + "            default: return null;\n"
                    + "        }\n"
                    + "    }\n"
                    + "}\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<TypeMirror> classes(TypeElement annotated, TypeElement annotation) {
        for (AnnotationMirror mirror : annotated.getAnnotationMirrors()) {
            if (mirror.getAnnotationType().asElement().equals(annotation)) {
                return mirror.getElementValues().values().stream()
                        .flatMap(v -> ((List<? extends AnnotationValue>) v.getValue()).stream())
                        .map(v -> (TypeMirror) v.getValue())
                        .toList();
            }
        }
        return List.of();
    }
}
