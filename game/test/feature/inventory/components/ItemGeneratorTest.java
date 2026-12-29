package feature.inventory.components;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import feature.inventory.Item;
import java.util.Random;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Tests weighted item selection without assets, a running game or statistical assertions. */
public class ItemGeneratorTest {

  /** Existing callers can still construct a generator without providing a random source. */
  @Test
  public void defaultConstructorStillGeneratesRegisteredItems() {
    ItemGenerator generator = new ItemGenerator();
    Item item = mock(Item.class);
    generator.addItem(() -> item, 1.0);

    assertSame(item, generator.generateItemData());
  }

  /** A missing source is rejected when the generator is constructed. */
  @Test
  public void rejectsNullRandomSource() {
    assertThrows(NullPointerException.class, () -> new ItemGenerator(null));
  }

  /** An empty generator fails without advancing the supplied random source. */
  @Test
  public void emptyGeneratorDoesNotConsumeRandomValues() {
    RandomGenerator random = mock(RandomGenerator.class);
    ItemGenerator generator = new ItemGenerator(random);

    assertThrows(IllegalStateException.class, generator::generateItemData);

    verifyNoInteractions(random);
  }

  /**
   * Preserves the existing inclusive upper boundary of each weighted interval.
   *
   * @param draw the controlled value in the interval from zero inclusive to one exclusive
   * @param selectedIndex the expected item index for weights 1, 2 and 1
   */
  @ParameterizedTest
  @MethodSource("weightedDraws")
  public void selectsAccordingToWeightsAtBoundaries(double draw, int selectedIndex) {
    RandomGenerator random = mock(RandomGenerator.class);
    when(random.nextDouble()).thenReturn(draw);
    ItemGenerator generator = new ItemGenerator(random);
    Item[] items = {mock(Item.class), mock(Item.class), mock(Item.class)};
    generator.addItem(() -> items[0], 1.0);
    generator.addItem(() -> items[1], 2.0);
    generator.addItem(() -> items[2], 1.0);

    assertSame(items[selectedIndex], generator.generateItemData());

    verify(random).nextDouble();
  }

  private static Stream<Arguments> weightedDraws() {
    return Stream.of(
        Arguments.of(0.0, 0),
        Arguments.of(Math.nextDown(0.25), 0),
        Arguments.of(0.25, 0),
        Arguments.of(Math.nextUp(0.25), 1),
        Arguments.of(Math.nextDown(0.75), 1),
        Arguments.of(0.75, 1),
        Arguments.of(Math.nextUp(0.75), 2),
        Arguments.of(Math.nextDown(1.0), 2));
  }

  /** Supplier hash codes do not affect the registration order used to map a draw to an item. */
  @Test
  public void selectsInRegistrationOrderRegardlessOfSupplierHashCodes() {
    RandomGenerator random = mock(RandomGenerator.class);
    when(random.nextDouble()).thenReturn(0.0, Math.nextDown(1.0));
    ItemGenerator generator = new ItemGenerator(random);
    Item first = mock(Item.class);
    Item second = mock(Item.class);
    generator.addItem(new FixedHashSupplier(first, 15), 1.0);
    generator.addItem(new FixedHashSupplier(second, 0), 1.0);

    assertSame(first, generator.generateItemData());
    assertSame(second, generator.generateItemData());
  }

  /** Only the selected supplier runs, and its returned instance is forwarded on every draw. */
  @Test
  @SuppressWarnings("unchecked")
  public void invokesOnlySelectedSupplierAndForwardsItsResult() {
    RandomGenerator random = mock(RandomGenerator.class);
    when(random.nextDouble()).thenReturn(0.75);
    ItemGenerator generator = new ItemGenerator(random);
    Supplier<Item> unused = mock(Supplier.class);
    Supplier<Item> selected = mock(Supplier.class);
    Item first = mock(Item.class);
    Item second = mock(Item.class);
    when(selected.get()).thenReturn(first, second);
    generator.addItem(unused, 1.0);
    generator.addItem(selected, 1.0);
    verifyNoInteractions(unused, selected);

    assertSame(first, generator.generateItemData());
    assertSame(second, generator.generateItemData());

    verifyNoInteractions(unused);
    verify(selected, times(2)).get();
    verify(random, times(2)).nextDouble();
  }

  /** Independent generators with the same seed and registration order select the same items. */
  @Test
  public void sameSeedReproducesSelectionsWithDifferentSupplierHashCodes() {
    ItemGenerator first = new ItemGenerator(new Random(42));
    ItemGenerator second = new ItemGenerator(new Random(42));
    Item[] items = {mock(Item.class), mock(Item.class), mock(Item.class)};
    first.addItem(new FixedHashSupplier(items[0], 15), 1.0);
    first.addItem(new FixedHashSupplier(items[1], 0), 2.0);
    first.addItem(new FixedHashSupplier(items[2], 7), 1.0);
    second.addItem(new FixedHashSupplier(items[0], 0), 1.0);
    second.addItem(new FixedHashSupplier(items[1], 7), 2.0);
    second.addItem(new FixedHashSupplier(items[2], 15), 1.0);

    for (int i = 0; i < 20; i++) {
      assertSame(first.generateItemData(), second.generateItemData());
    }
  }

  /** Reset clears entries and their total weight while retaining the supplied random source. */
  @Test
  public void resetClearsOldItemsAndWeightsWithoutReplacingRandomSource() {
    RandomGenerator random = mock(RandomGenerator.class);
    when(random.nextDouble()).thenReturn(0.0, 0.5);
    ItemGenerator generator = new ItemGenerator(random);
    Item old = mock(Item.class);
    generator.addItem(() -> old, 100.0);
    assertSame(old, generator.generateItemData());

    generator.reset();
    assertThrows(IllegalStateException.class, generator::generateItemData);
    Item first = mock(Item.class);
    Item second = mock(Item.class);
    generator.addItem(() -> first, 1.0);
    generator.addItem(() -> second, 3.0);

    assertSame(second, generator.generateItemData());
    verify(random, times(2)).nextDouble();
  }

  private static final class FixedHashSupplier implements Supplier<Item> {
    private final Item item;
    private final int hash;

    private FixedHashSupplier(Item item, int hash) {
      this.item = item;
      this.hash = hash;
    }

    @Override
    public Item get() {
      return item;
    }

    @Override
    public int hashCode() {
      return hash;
    }
  }
}
