package opensuite.intruder;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.List;

/** Tests the pure payload maths of the added Intruder payload types. */
public final class PayloadGeneratorsTest {

    public void run() {
        Harness.suite("intruder payload generators");

        Harness.test("custom iterator pairs every item with its separators, fastest on the right", () -> {
            List<String> out = CustomIteratorGenerator.combine(
                    List.of(List.of("a", "b"), List.of(), List.of("1", "2")),
                    List.of("@", ".", ""), 100);
            Expect.equal(out, List.of("a@1", "a@2", "b@1", "b@2"), "empty position skipped with its separator");
            Expect.isTrue(CustomIteratorGenerator.combine(List.of(List.of(), List.of()), List.of("", ""), 100).isEmpty(),
                    "nothing to iterate");
            Expect.equal(CustomIteratorGenerator.combine(List.of(List.of("x", "y", "z")), List.of(","), 2).size(), 2, "capped");
        });

        Harness.test("character blocks repeat the base string across a length range", () -> {
            List<String> out = CharacterBlocksGenerator.blocks("AB", 2, 6, 2, 100, false);
            Expect.equal(out, List.of("AB", "ABAB", "ABABAB"), "lengths 2, 4, 6");
            Expect.equal(out.get(2).length(), 6, "exact length even when not a multiple of the base");
            Expect.equal(CharacterBlocksGenerator.blocks("A", 0, 0, 1, 100, false), List.of(""), "zero length");
            Expect.isTrue(CharacterBlocksGenerator.blocks("", 1, 9, 1, 100, false).isEmpty(), "no base, no blocks");
            Expect.isTrue(CharacterBlocksGenerator.blocks("A", 9, 1, 1, 100, false).isEmpty(), "max below min");
        });

        Harness.test("character frobber raises one character's code per variant", () -> {
            Expect.equal(CharacterFrobberGenerator.frob("Abz"), List.of("Bbz", "Acz", "Ab{"), "each position in turn");
            Expect.equal(CharacterFrobberGenerator.frob("ÿ").get(0), "\u0000", "wraps within a byte");
            Expect.isTrue(CharacterFrobberGenerator.frob("").isEmpty(), "empty value");
        });

        Harness.test("bit flipper flips each selected bit of every byte", () -> {
            List<String> all = BitFlipperGenerator.flip("A", false, 0xff);
            Expect.equal(all.size(), 8, "eight bits of one byte");
            Expect.equal(all.get(0), "@", "'A' 0x41 flip bit 0 -> 0x40");
            Expect.equal(BitFlipperGenerator.flip("A", false, 0x01), List.of("@"), "only the chosen bit");
            List<String> hex = BitFlipperGenerator.flip("41", true, 0x01);
            Expect.equal(hex, List.of("40"), "hex in, hex out");
            Expect.isTrue(BitFlipperGenerator.flip("xyz", true, 0xff).isEmpty(), "invalid hex gives nothing");
        });
    }
}
