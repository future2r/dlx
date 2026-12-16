package name.ulbricht.dlx.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Memory")
final class MemoryTest {

    private Memory mem;

    @BeforeEach
    void setUp() {
        this.mem = new Memory(64);
    }

    @Test
    @DisplayName("size returns constructor argument")
    void sizeReturnsConstructorArgument() {
        assertEquals(64, this.mem.size());
        assertEquals(256, new Memory(256).size());
    }

    @Test
    @DisplayName("memory is zero initialised")
    void memoryIsZeroInitialised() {
        for (var addr = 0; addr < this.mem.size(); addr++) {
            assertEquals(0, this.mem.loadByteU(addr));
        }
    }

    @Nested
    @DisplayName("Byte access")
    final class ByteAccess {

        @Test
        @DisplayName("store and load byte")
        void storeAndLoadByte() {
            MemoryTest.this.mem.storeByte(0, 0x7F);
            assertEquals(0x7F, MemoryTest.this.mem.loadByte(0));
            assertEquals(0x7F, MemoryTest.this.mem.loadByteU(0));
        }

        @Test
        @DisplayName("load byte sign extends")
        void loadByteSignExtends() {
            MemoryTest.this.mem.storeByte(0, 0xFF); // -1 as signed byte
            assertEquals(-1, MemoryTest.this.mem.loadByte(0));
        }

        @Test
        @DisplayName("load byte U zero extends")
        void loadByteUZeroExtends() {
            MemoryTest.this.mem.storeByte(0, 0xFF);
            assertEquals(255, MemoryTest.this.mem.loadByteU(0));
        }

        @Test
        @DisplayName("store byte keeps only lower eight bits")
        void storeByteKeepsOnlyLowerEightBits() {
            MemoryTest.this.mem.storeByte(0, 0x1AB); // only 0xAB should be stored
            assertEquals(0xAB, MemoryTest.this.mem.loadByteU(0));
        }
    }

    @Nested
    @DisplayName("Half-word access")
    final class HalfWordAccess {

        @Test
        @DisplayName("store and load half word big endian")
        void storeAndLoadHalfWordBigEndian() {
            MemoryTest.this.mem.storeHalfWord(4, 0x1234);
            assertEquals(0x12, MemoryTest.this.mem.loadByteU(4));
            assertEquals(0x34, MemoryTest.this.mem.loadByteU(5));
        }

        @Test
        @DisplayName("load half word sign extends")
        void loadHalfWordSignExtends() {
            MemoryTest.this.mem.storeHalfWord(0, 0x8000); // negative in 16-bit two's complement
            assertEquals((short) 0x8000, MemoryTest.this.mem.loadHalfWord(0)); // -32768
        }

        @Test
        @DisplayName("load half word U zero extends")
        void loadHalfWordUZeroExtends() {
            MemoryTest.this.mem.storeHalfWord(0, 0x8000);
            assertEquals(0x8000, MemoryTest.this.mem.loadHalfWordU(0)); // 32768
        }

        @Test
        @DisplayName("store half word keeps only lower sixteen bits")
        void storeHalfWordKeepsOnlyLowerSixteenBits() {
            MemoryTest.this.mem.storeHalfWord(0, 0x1ABCD);
            assertEquals(0xABCD, MemoryTest.this.mem.loadHalfWordU(0));
        }
    }

    @Nested
    @DisplayName("Word access")
    final class WordAccess {

        @Test
        @DisplayName("store and load word big endian")
        void storeAndLoadWordBigEndian() {
            MemoryTest.this.mem.storeWord(0, 0x12345678);
            assertEquals(0x12, MemoryTest.this.mem.loadByteU(0));
            assertEquals(0x34, MemoryTest.this.mem.loadByteU(1));
            assertEquals(0x56, MemoryTest.this.mem.loadByteU(2));
            assertEquals(0x78, MemoryTest.this.mem.loadByteU(3));
        }

        @Test
        @DisplayName("store and load word round trip")
        void storeAndLoadWordRoundTrip() {
            MemoryTest.this.mem.storeWord(8, 0xDEADBEEF);
            assertEquals(0xDEADBEEF, MemoryTest.this.mem.loadWord(8));
        }

        @Test
        @DisplayName("store word negative value")
        void storeWordNegativeValue() {
            MemoryTest.this.mem.storeWord(0, -1);
            assertEquals(-1, MemoryTest.this.mem.loadWord(0));
        }

        @Test
        @DisplayName("store word min and max")
        void storeWordMinAndMax() {
            MemoryTest.this.mem.storeWord(0, Integer.MIN_VALUE);
            MemoryTest.this.mem.storeWord(4, Integer.MAX_VALUE);
            assertEquals(Integer.MIN_VALUE, MemoryTest.this.mem.loadWord(0));
            assertEquals(Integer.MAX_VALUE, MemoryTest.this.mem.loadWord(4));
        }
    }

    @Nested
    @DisplayName("Program loading")
    final class ProgramLoading {

        @Test
        @DisplayName("load program writes words sequentially")
        void loadProgramWritesWordsSequentially() {
            final byte[] program = {
                0x11, 0x11, 0x11, 0x11,
                0x22, 0x22, 0x22, 0x22,
                0x33, 0x33, 0x33, 0x33
            };
            MemoryTest.this.mem.storeProgram(program);
            assertEquals(0x11111111, MemoryTest.this.mem.loadWord(0));
            assertEquals(0x22222222, MemoryTest.this.mem.loadWord(4));
            assertEquals(0x33333333, MemoryTest.this.mem.loadWord(8));
        }
    }

    @Nested
    @DisplayName("Boundary checks")
    final class BoundaryChecks {

        @Test
        @DisplayName("load byte at last valid address")
        void loadByteAtLastValidAddress() {
            MemoryTest.this.mem.storeByte(63, 42);
            assertEquals(42, MemoryTest.this.mem.loadByte(63));
        }

        @Test
        @DisplayName("load byte out of bounds throws")
        void loadByteOutOfBoundsThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.loadByte(64));
        }

        @Test
        @DisplayName("load byte negative address throws")
        void loadByteNegativeAddressThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.loadByte(-1));
        }

        @Test
        @DisplayName("load half word at last valid address")
        void loadHalfWordAtLastValidAddress() {
            MemoryTest.this.mem.storeHalfWord(62, 0x1234);
            assertEquals(0x1234, MemoryTest.this.mem.loadHalfWordU(62));
        }

        @Test
        @DisplayName("load half word one byte before end throws")
        void loadHalfWordOneByteBeforeEndThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.loadHalfWord(63));
        }

        @Test
        @DisplayName("load word at last valid address")
        void loadWordAtLastValidAddress() {
            MemoryTest.this.mem.storeWord(60, 0x0ABCDEF0);
            assertEquals(0x0ABCDEF0, MemoryTest.this.mem.loadWord(60));
        }

        @Test
        @DisplayName("load word one byte before end throws")
        void loadWordOneByteBeforeEndThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.loadWord(61));
        }

        @Test
        @DisplayName("words and half words must be aligned, bytes need not")
        void unalignedAccessThrows() {
            final var memory = MemoryTest.this.mem;
            for (final var addr : new int[] { 1, 2, 3 }) {
                assertThrows(IllegalArgumentException.class, () -> memory.loadWord(addr));
                assertThrows(IllegalArgumentException.class, () -> memory.storeWord(addr, -1));
            }
            assertThrows(IllegalArgumentException.class, () -> memory.loadHalfWord(1));
            assertThrows(IllegalArgumentException.class, () -> memory.loadHalfWordU(1));
            assertThrows(IllegalArgumentException.class, () -> memory.storeHalfWord(1, -1));
            assertEquals(0, memory.loadWord(0));

            memory.storeHalfWord(2, 0x0102);
            assertEquals(2, memory.loadByte(3));
        }

        @Test
        @DisplayName("access at the largest addresses throws instead of overflowing")
        void largestAddressesThrow() {
            assertThrows(IllegalArgumentException.class,
                    () -> MemoryTest.this.mem.loadWord(Integer.MAX_VALUE - 1));
            assertThrows(IllegalArgumentException.class,
                    () -> MemoryTest.this.mem.storeHalfWord(Integer.MAX_VALUE, 0));
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.loadByte(-1));
        }

        @Test
        @DisplayName("a program larger than the memory is rejected completely")
        void tooLargeProgramThrows() {
            final var program = new byte[65];
            program[0] = 1;
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.storeProgram(program));
            assertEquals(0, MemoryTest.this.mem.loadByte(0));
        }

        @Test
        @DisplayName("store byte out of bounds throws")
        void storeByteOutOfBoundsThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.storeByte(64, 0));
        }

        @Test
        @DisplayName("store half word out of bounds throws")
        void storeHalfWordOutOfBoundsThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.storeHalfWord(63, 0));
        }

        @Test
        @DisplayName("store word out of bounds throws")
        void storeWordOutOfBoundsThrows() {
            assertThrows(IllegalArgumentException.class, () -> MemoryTest.this.mem.storeWord(61, 0));
        }
    }
}
