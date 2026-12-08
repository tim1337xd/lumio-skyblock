package dev.tim1337.lumio.skyblock;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No shader of the add-on uses a word GLSL 3.30 reserves for later use as a name. Some drivers take such a name, others refuse the whole shader:
 * NVIDIA's OpenGL driver refused gui_glass for its variable "packed" (2026-12-07), and the panels and the menu lost their background on OpenGL there,
 * while Vulkan and the Mac took it.
 */
class ShaderReservedWordsTest {
	private static final Path SHADERS = Path.of("src/main/resources/assets/lumio-skyblock/shaders");
	/** GLSL 3.30, section 3.6: the words reserved for future use (all the drivers may refuse them). */
	static final Set<String> RESERVED = Set.of("common", "partition", "active", "asm", "class", "union", "enum", "typedef", "template", "this", "packed",
		"goto", "inline", "noinline", "volatile", "public", "static", "extern", "external", "interface", "long", "short", "double", "half", "fixed",
		"unsigned", "superp", "input", "output", "hvec2", "hvec3", "hvec4", "dvec2", "dvec3", "dvec4", "fvec2", "fvec3", "fvec4", "sampler3DRect",
		"filter", "image1D", "image2D", "image3D", "imageCube", "iimage1D", "iimage2D", "iimage3D", "iimageCube", "uimage1D", "uimage2D", "uimage3D",
		"uimageCube", "image1DArray", "image2DArray", "iimage1DArray", "iimage2DArray", "uimage1DArray", "uimage2DArray", "image1DShadow",
		"image2DShadow", "image1DArrayShadow", "image2DArrayShadow", "imageBuffer", "iimageBuffer", "uimageBuffer", "sizeof", "cast", "namespace",
		"using");
	private static final Pattern COMMENTS = Pattern.compile("//[^\n]*|/\\*.*?\\*/", Pattern.DOTALL);
	private static final Pattern WORD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

	@Test
	void noShaderUsesAReservedWord() throws IOException {
		List<Path> files = shaders(SHADERS);
		assertTrue(files.size() >= 2, "the shaders were found: " + files.size());
		assertEquals(List.of(), reservedWordsIn(files, SHADERS), "reserved words of GLSL used in the add-on's shaders");
	}

	/** The check itself finds a reserved word outside a comment, and none inside one. */
	@Test
	void theCheckFindsAReservedName() {
		assertEquals(List.of("packed"), reservedWords("// packed in a comment\nint packed = 1; /* this */"));
	}

	static List<Path> shaders(Path root) throws IOException {
		try (Stream<Path> walk = Files.walk(root)) {
			return walk.filter(p -> p.toString().endsWith(".vsh") || p.toString().endsWith(".fsh") || p.toString().endsWith(".glsl")).sorted().toList();
		}
	}

	static List<String> reservedWordsIn(List<Path> files, Path root) throws IOException {
		List<String> found = new ArrayList<>();
		for (Path file : files) {
			for (String word : reservedWords(Files.readString(file, StandardCharsets.UTF_8))) {
				found.add(root.relativize(file).toString().replace('\\', '/') + ": " + word);
			}
		}
		return found;
	}

	static List<String> reservedWords(String source) {
		List<String> found = new ArrayList<>();
		Matcher words = WORD.matcher(COMMENTS.matcher(source).replaceAll(" "));
		while (words.find()) {
			if (RESERVED.contains(words.group()) && !found.contains(words.group())) {
				found.add(words.group());
			}
		}
		return found;
	}
}
