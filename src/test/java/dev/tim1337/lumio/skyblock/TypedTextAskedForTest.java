package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Whatever takes typed characters asks for them. On Minecraft 26.3 the game gets no character unless a field asks on every frame
 * ({@code ScreenInput.wantText()}), and nothing else shows that it is missing: the test client's typing goes past it. Read from the compiled classes: a
 * class with a {@code charTyped} or a method that takes a {@code CharacterEvent} must ask in one of its drawing methods, or stand in {@link #ASKED_BY} with who asks for it. Asking in {@code init} lasts one frame and does not count.
 */
class TypedTextAskedForTest {
	private static final String ROOT = "dev/tim1337/lumio/skyblock/";
	private static final String ASK = "dev/tim1337/lumio/api/experimental/util/ScreenInput";
	/** What a method that draws gets, so it runs on every frame. */
	private static final List<String> DRAWS_WITH = List.of("Lnet/minecraft/client/gui/GuiGraphicsExtractor;", "Ldev/tim1337/lumio/ui/Ui;", "Ldev/tim1337/lumio/api/draw/Canvas;");
	/** What is only handed its characters: by whom, who asks for all of it. */
	private static final Map<String, Set<String>> ASKED_BY = new TreeMap<>(Map.of(
		"hud/buttons/ButtonEditorScreen", Set.of("hud/buttons/TextField"),
		"hud/buttons/IconPicker", Set.of("hud/buttons/TextField"),
		"SkyBlockScreenHooks", Set.of("hud/StorageOverlay", "hud/WardrobeOverlay", "hud/ItemListFeature")));

	@Test
	void whatTakesTypedCharactersAsksForThem() throws IOException {
		Set<String> takes = new TreeSet<>();
		Set<String> asks = new TreeSet<>();
		Path classes = Path.of(SkyBlockFeatures.class.getProtectionDomain().getCodeSource().getLocation().getPath().replaceFirst("^/(?=[A-Za-z]:)", ""));
		assertTrue(Files.isDirectory(classes), "the compiled classes: " + classes);
		try (Stream<Path> files = Files.walk(classes)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
				try (InputStream in = Files.newInputStream(file)) {
					read(in, takes, asks);
				}
			}
		}
		assertTrue(takes.size() >= 10, "the classes were found: " + takes);
		assertTrue(asks.contains("hud/StorageOverlay"), "the asking was found: " + asks);
		List<String> never = new ArrayList<>();
		for (String name : takes) {
			if (asks.contains(name)) {
				continue;
			}
			Set<String> by = ASKED_BY.get(name);
			if (by == null) {
				never.add(name + " takes typed characters and never asks for them (ScreenInput.wantText() on every frame its field has the focus)");
			} else {
				by.stream().filter(asker -> !asks.contains(asker)).sorted().forEach(asker -> never.add(name + ": " + asker + " does not ask"));
			}
		}
		assertEquals(List.of(), never);
		assertEquals(Set.of(), ASKED_BY.keySet().stream().filter(name -> !takes.contains(name)).collect(java.util.stream.Collectors.toSet()), "no longer take characters");
	}

	private static void read(InputStream in, Set<String> takes, Set<String> asks) throws IOException {
		new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
			private String owner;

			@Override
			public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
				owner = name.replaceFirst("\\$.*", "").substring(ROOT.length());
			}

			@Override
			public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
				boolean typed = (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_SYNTHETIC)) == 0 && (name.equals("charTyped") || descriptor.contains("CharacterEvent;"));
				boolean draws = DRAWS_WITH.stream().anyMatch(descriptor::contains);
				return new MethodVisitor(Opcodes.ASM9) {
					private int instructions;

					@Override
					public void visitMethodInsn(int opcode, String target, String called, String calledDescriptor, boolean isInterface) {
						instructions++;
						if (draws && target.equals(ASK) && called.equals("wantText")) {
							asks.add(owner);
						}
					}

					@Override
					public void visitVarInsn(int opcode, int index) {
						instructions++;
					}

					@Override
					public void visitEnd() {
						// one that only answers "no" (the default of a control or a setup step) takes nothing
						if (typed && instructions > 0) {
							takes.add(owner);
						}
					}
				};
			}
		}, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
	}
}
