package cc.alcina.framework.gwt.client.story;

import java.lang.System.Logger.Level;
import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import cc.alcina.framework.common.client.collections.FilterOperator;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.meta.Feature;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.gwt.client.story.Story.Action.Location;
import cc.alcina.framework.gwt.client.story.Story.Action.Location.Axis;
import cc.alcina.framework.gwt.client.story.Story.Attribute.Entry;
import cc.alcina.framework.gwt.client.story.StoryTeller.Visit;
import cc.alcina.framework.gwt.client.story.TellerContext.Device;
import cc.alcina.framework.gwt.client.util.LineCallback;
import cc.alcina.framework.meta.cc.alcina.framework.gwt.client.story.Feature_Story;

/**
 * <h2>Goal</h2>
 * <p>
 * A story is the journey along a path whose {@link Point}s illustrate a
 * {@link Feature} or group of features.
 * <p>
 * It has similarities to both a tour and test sequence - both of which it's
 * intended to eventually replace.
 * <h3>An example - suggestor/filtering in selection
 * traversal/croissanteria</h3>
 * 
 * <pre>
 * <code>
 - the journey:
  - [dep] ensure the alc dev console is running on port x and has executed the croissanteria selection traversal
  - [dep] ensure the app suggestor is cleared
  - enter "flour" in the suggestor
  - observe the change in the displayed selections
 - the notes (i.e. the 'tour' that should be output as a doc or as inline/in-app help):
  - annotate a (non-flour) selection [point 'enter text ['flour'].1'] [doc level debug]['this selection will be filtered out']
  - display a ui hint showing where to click (the suggestor)[point 'enter text ['flour'].2'][doc level info]
  - mark a flour selection, explaining the change [point 'selections filtered'.1][doc level info]
 - the commentary:
  - this belongs at the ui/header component/suggestor path
   - [ancestor] document what the ui does
   - [ancestor] document what the header does
   - [ancestor] document what the suggestor does
  - filter selections for investigation by typing a string. it will match text contents of input nodes
     and can be customised to match any aspect of a node (such as index in the document text run)
  - the Story readme:
    - always use a ui action (rather than say going to a url) if possible - that helps the story, even if the 
	  test could be done with a url
	- naming - top-level names should be prefixed, inner should not (so Feature_X is prefixed, 
	  Feature_X.Feature_XY is discouraged, Feature_X.Y better. See Alcina code-conventions.md)
  

 * </code>
 * </pre>
 */
@Feature.Ref(Feature_Story.class)
public interface Story {
	/**
	 *
	 * @return the top-level feature illustrated by the story
	 */
	default Class<? extends Feature> getFeature() {
		return getPoint().getFeature();
	}

	/**
	 *
	 * @return the top-level point illustrating the feature
	 */
	Point getPoint();

	/**
	 * <p>
	 * A marker interface, modelled by subtypes which represent particular
	 * states in the environment of the Story. A {@link Point} can provide
	 * and/or require states, required state resolution will be resolved before
	 * the Point is told
	 * 
	 * <p>
	 * State resolvers should be idempotent, and query their context to avoid
	 * multiple-execution
	 */
	public interface State {
		/*
		 * Marker interface, implemented by providers. The default execution
		 * behaviour is for a state to be resolved (added to the set of resolved
		 * states) once the Provider Point is visited. For async/parallel
		 * dependency resolution, that behaviour would need to be overridden
		 */
		@Registration.NonGenericSubtypes(Provider.class)
		public interface Provider<S extends State>
				extends Point, Registration.AllSubtypesClient {
			default Class<? extends State> resolvesState() {
				return Reflections.at(this).firstGenericBound();
			}

			default void withContext(TellerContext context) {
			}
		}
	}

	/**
	 * A configuration key for a story - used for instance to specify that a app
	 * (such as a devconsole) should be restarted.
	 * 
	 * T is the type of the attribute value
	 */
	public interface Attribute<T> {
		public static class Entry<V, A extends Attribute<V>> {
			V value;

			public Entry(V value) {
				this.value = value;
			}

			public V get() {
				return value;
			}

			public V orElse(V _default) {
				return value != null ? value : _default;
			}
		}
	}

	/*
	 * Copied from org.openqa.selenium.Keys
	 */
	public interface Keys {
		public static final String TAB = "\uE004";

		public static final String ENTER = "\uE007";
	}

	/**
	 * A naming container (short for 'Declarative'). The single/repeated pattern
	 * is for annotation readability
	 */
	public interface Decl {
		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		@Repeatable(Requires.class)
		public @interface Require {
			Class<? extends Story.State> value();
		}

		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Requires {
			Require[] value();
		}

		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		@Repeatable(Children.class)
		public @interface Child {
			Class<? extends Story.Point> value();
		}

		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Children {
			Child[] value();
		}

		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Feature {
			Class<? extends cc.alcina.framework.common.client.meta.Feature> value();
		}

		/*
		 * A todo note
		 */
		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Todo {
			String value();
		}

		/**
		 * Declarative actions
		 * 
		 */
		public interface Action {
			/*
			 * A marker - annotations registered at this key by this will be
			 * used to populate declarative Points
			 */
			public interface DeclarativeAction {
				public static boolean isAnnotate(Class<?> clazz) {
					return Reflections.isAssignableFrom(
							Decl.Action.Annotate.class, clazz);
				}

				public static boolean isNotAnnotate(Class<?> clazz) {
					return !isAnnotate(clazz);
				}
			}

			@Registration.NonGenericSubtypes(Function.class)
			public interface Function<A extends Annotation>
					extends Registration.AllSubtypes {
				Story.Action apply(A ann);
			}

			public interface Code {
			}

			public interface Environment {
				/**
				 * Mark the current downloads folder (to await changes)
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface MarkDownloads {
					public static class ConverterImpl
							implements Function<MarkDownloads> {
						@Override
						public Story.Action apply(MarkDownloads ann) {
							return new Story.Action.Environment.MarkDownloads();
						}
					}
				}

				/**
				 * Mark the current downloads folder (to await changes)
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitNewDownload {
					/**
					 * 
					 * @return the new download regex to match
					 */
					String value() default ".*";

					public static class ConverterImpl
							implements Function<AwaitNewDownload> {
						@Override
						public Story.Action apply(AwaitNewDownload ann) {
							return new Story.Action.Environment.AwaitNewDownload(
									ann.value());
						}
					}
				}
			}

			/**
			 * <p>
			 * Actions which annotate the UI - a separate logical unit to the
			 * Story.Action tree. Since these should not have side-effects,
			 * multiple annotate actions can be defined at a point (and executed
			 * in sequence) - generally as part of the story documentation
			 * <p>
			 * By default, they're not enabled - see
			 * {@link Story.Action.Annotate}
			 */
			public interface Annotate {
				/**
				 * Highlight the first matched UI node
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Highlight {
					public static class ConverterImpl
							implements Function<Highlight> {
						@Override
						public Story.Action apply(Highlight ann) {
							return new Story.Action.Annotate.Highlight();
						}
					}
				}

				/**
				 * Add a caption relative to the first matched UI node
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Caption {
					String value();

					public static class ConverterImpl
							implements Function<Caption> {
						@Override
						public Story.Action.Annotate apply(Caption ann) {
							return new Story.Action.Annotate.Caption();
						}
					}
				}

				/**
				 * Highlight the first matched UI node
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Screenshot {
					public static class ConverterImpl
							implements Function<Screenshot> {
						@Override
						public Story.Action.Annotate apply(Screenshot ann) {
							return new Story.Action.Annotate.Screenshot();
						}
					}
				}

				/**
				 * Highlight the first matched UI node
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Clear {
					public static class ConverterImpl
							implements Function<Clear> {
						@Override
						public Story.Action.Annotate apply(Clear ann) {
							return new Story.Action.Annotate.Clear();
						}
					}
				}

				/**
				 * <p>
				 * Perform these three (basically default sequence) actions
				 * 
				 * <p>
				 * <b>Note</b> Only add this to a leaf point - if you need to
				 * document a branch point feature, add a 'screenshot leaf' as
				 * the first child - e.g.
				 * 
				 * <pre>
				 * <code>
				 * //no screenshot
				 * &#x40;Decl.Child(Doc_Fature_X.class)
				 * class Point_Feature_X
				 * &#x40;Decl.Label("Feature_X label")
				 * &#x40;Decl.Description("Feature_X desc")
				 * &#x40;Decl.Action.Annotate.HighlightScreenshotClear
				 *   class Doc_Fature_X
				 * </code>
				 * </pre>
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface HighlightScreenshotClear {
					public static class ConverterImpl
							implements Function<HighlightScreenshotClear> {
						@Override
						public Story.Action.Annotate
								apply(HighlightScreenshotClear ann) {
							return new Story.Action.Annotate.HighlightScreenshotClear();
						}
					}
				}
			}

			/**
			 * UI actions. Could be done as annotation/type - but this way reads
			 * better. This includes navigation actions
			 */
			public interface UI {
				/** A click action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Click {
					boolean right() default false;

					boolean shift() default false;

					public static class ConverterImpl
							implements Function<Click> {
						@Override
						public Story.Action apply(Click ann) {
							return new Story.Action.Ui.Click()
									.withRight(ann.right())
									.withShift(ann.shift());
						}
					}
				}

				/** A hover action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				//
				public @interface Hover {
					public static class ConverterImpl
							implements Function<Hover> {
						@Override
						public Story.Action apply(Hover ann) {
							return new Story.Action.Ui.Hover();
						}
					}
				}

				/** A TestPresent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				////
				public @interface TestPresent {
					public static class ConverterImpl
							implements Function<TestPresent> {
						@Override
						public Story.Action apply(TestPresent ann) {
							return new Story.Action.Ui.TestPresent();
						}
					}
				}

				/** An AwaitPresent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitPresent {
					public static class ConverterImpl
							implements Function<AwaitPresent> {
						@Override
						public Story.Action apply(AwaitPresent ann) {
							return new Story.Action.Ui.AwaitPresent();
						}
					}
				}

				/** An AwaitSelection action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitSelection {
					public static class ConverterImpl
							implements Function<AwaitSelection> {
						@Override
						public Story.Action apply(AwaitSelection ann) {
							return new Story.Action.Ui.AwaitSelection();
						}
					}
				}

				/** An ScrollIntoView action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface ScrollIntoView {
					public static class ConverterImpl
							implements Function<ScrollIntoView> {
						@Override
						public Story.Action apply(ScrollIntoView ann) {
							return new Story.Action.Ui.ScrollIntoView();
						}
					}
				}

				/** An AwaitAbsent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitAbsent {
					public static class ConverterImpl
							implements Function<AwaitAbsent> {
						@Override
						public Story.Action apply(AwaitAbsent ann) {
							return new Story.Action.Ui.AwaitAbsent();
						}
					}
				}

				/** A TestAbsent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface TestAbsent {
					int resetIfPresent() default 0;

					public static class ConverterImpl
							implements Function<TestAbsent> {
						@Override
						public Story.Action apply(TestAbsent ann) {
							return new Story.Action.Ui.TestAbsent()
									.withRetestIfPresent(ann.resetIfPresent());
						}
					}
				}

				/**
				 * <p>
				 * A (send) keys action
				 * <p>
				 * To send a control code, use
				 * Decl.Action.UI.KeyConstant(SeleniumKeys.RETURN) etc
				 * 
				 * <p>
				 * Note that by default this clears the element (which is not
				 * Selenium default)
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Keys {
					String value();

					boolean clear() default false;

					public static class ConverterImpl
							implements Function<Keys> {
						@Override
						public Story.Action apply(Keys ann) {
							return new Story.Action.Ui.Keys()
									.withClear(ann.clear())
									.withText(ann.value());
						}
					}
				}

				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface KeysWithClear {
					String value();

					public static class ConverterImpl
							implements Function<KeysWithClear> {
						@Override
						public Story.Action apply(KeysWithClear ann) {
							return new Story.Action.Ui.Keys().withClear(true)
									.withText(ann.value());
						}
					}
				}

				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface KeyConstant {
					SeleniumKeys value() default SeleniumKeys.NULL;

					public static class ConverterImpl
							implements Function<KeyConstant> {
						@Override
						public Story.Action apply(KeyConstant ann) {
							return new Story.Action.Ui.Keys()
									.withConstant(ann.value());
						}
					}
				}

				/** Define a script action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Script {
					String value();

					public static class ConverterImpl
							implements Function<Script> {
						@Override
						public Story.Action apply(Script ann) {
							return new Story.Action.Ui.Script()
									.withText(ann.value());
						}
					}
				}

				/** Define a resizeviewport action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface ResizeViewport {
					int width() default 0;

					int height() default 0;

					boolean maximise() default false;

					public static class ConverterImpl
							implements Function<ResizeViewport> {
						@Override
						public Story.Action apply(ResizeViewport ann) {
							return new Story.Action.Ui.ResizeViewport(
									ann.width(), ann.height(), ann.maximise());
						}
					}
				}

				/** Define a FocusWindow action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface FocusWindow {
					public static class ConverterImpl
							implements Function<FocusWindow> {
						@Override
						public Story.Action apply(FocusWindow ann) {
							return new Story.Action.Ui.FocusWindow();
						}
					}
				}

				/** Define a CloseWindow action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface CloseWindow {
					public static class ConverterImpl
							implements Function<CloseWindow> {
						@Override
						public Story.Action apply(CloseWindow ann) {
							return new Story.Action.Ui.CloseWindow();
						}
					}
				}

				public interface Select {
					/** Define a select-by-value action */
					@Retention(RetentionPolicy.RUNTIME)
					@Documented
					@Target({ ElementType.TYPE })
					@Registration(DeclarativeAction.class)
					public @interface ByValue {
						String value();

						public static class ConverterImpl
								implements Function<ByValue> {
							@Override
							public Story.Action apply(ByValue ann) {
								return new Story.Action.Ui.SelectByValue()
										.withText(ann.value());
							}
						}
					}

					/** A select-by-text action */
					@Retention(RetentionPolicy.RUNTIME)
					@Documented
					@Target({ ElementType.TYPE })
					@Registration(DeclarativeAction.class)
					public @interface ByText {
						String value();

						public static class ConverterImpl
								implements Function<ByText> {
							@Override
							public Story.Action apply(ByText ann) {
								return new Story.Action.Ui.SelectByText()
										.withText(ann.value());
							}
						}
					}
				}

				/**
				 * A wait action. Use sparingly (normally prefer waiting for
				 * some ui change to indicate ready-to-proceed, but that's not
				 * always easy with romcom)
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Wait {
					int value();

					public static class ConverterImpl
							implements Function<Wait> {
						@Override
						public Story.Action apply(Wait ann) {
							return new Story.Action.Ui.Wait()
									.withValue(ann.value());
						}
					}
				}

				/** An AwaitAttributePresent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitAttributePresent {
					String value();

					public static class ConverterImpl
							implements Function<AwaitAttributePresent> {
						@Override
						public Story.Action apply(AwaitAttributePresent ann) {
							return new Story.Action.Ui.AwaitAttributePresent()
									.withText(ann.value());
						}
					}
				}

				/** An TestAttributePresent action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface TestAttributePresent {
					String value();

					public static class ConverterImpl
							implements Function<TestAttributePresent> {
						@Override
						public Story.Action apply(TestAttributePresent ann) {
							return new Story.Action.Ui.TestAttributePresent()
									.withText(ann.value());
						}
					}
				}

				/** An TestAttributeValue action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface TestAttributeValue {
					String name();

					String value();

					FilterOperator operator() default FilterOperator.EQ;

					public static class ConverterImpl
							implements Function<TestAttributeValue> {
						@Override
						public Story.Action apply(TestAttributeValue ann) {
							Story.Action.Ui.TestAttributeValue action = new Story.Action.Ui.TestAttributeValue();
							action.withName(ann.name());
							action.withText(ann.value());
							action.operator = ann.operator();
							return action;
						}
					}
				}

				/** An AwaitAttributeValue action */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface AwaitAttributeValue {
					String name();

					String value();

					FilterOperator operator() default FilterOperator.EQ;

					public static class ConverterImpl
							implements Function<AwaitAttributeValue> {
						@Override
						public Story.Action apply(AwaitAttributeValue ann) {
							Story.Action.Ui.AwaitAttributeValue action = new Story.Action.Ui.AwaitAttributeValue();
							action.withName(ann.name());
							action.withText(ann.value());
							action.operator = ann.operator();
							return action;
						}
					}
				}

				public interface Navigation {
					/** A go-to-url action */
					@Retention(RetentionPolicy.RUNTIME)
					@Documented
					@Target({ ElementType.TYPE })
					@Registration(DeclarativeAction.class)
					public @interface Go {
						public static class ConverterImpl
								implements Function<Go> {
							@Override
							public Story.Action apply(Go ann) {
								return new Story.Action.Ui.Go();
							}
						}
					}

					/**
					 * A get-the-url action (direct http call, not a browser
					 * navigation)
					 */
					@Retention(RetentionPolicy.RUNTIME)
					@Documented
					@Target({ ElementType.TYPE })
					@Registration(DeclarativeAction.class)
					public @interface Get {
						public static class ConverterImpl
								implements Function<Get> {
							@Override
							public Story.Action apply(Get ann) {
								return new Story.Action.Ui.Get();
							}
						}
					}

					/** A refresh-url action */
					@Retention(RetentionPolicy.RUNTIME)
					@Documented
					@Target({ ElementType.TYPE })
					@Registration(DeclarativeAction.class)
					public @interface Refresh {
						public static class ConverterImpl
								implements Function<Refresh> {
							@Override
							public Story.Action apply(Refresh ann) {
								return new Story.Action.Ui.Refresh();
							}
						}
					}
				}

				/**
				 * A mark action - stores an element ref (one only) for later
				 * awaitremoval
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface Mark {
					public static class ConverterImpl
							implements Function<Mark> {
						@Override
						public Story.Action apply(Mark ann) {
							return new Story.Action.Ui.Mark();
						}
					}
				}

				/**
				 * A select area action - select a screen area relative to elem
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface SelectArea {
					public static class ConverterImpl
							implements Function<SelectArea> {
						@Override
						public Story.Action apply(SelectArea ann) {
							return new Story.Action.Ui.SelectArea(ann.fromX(),
									ann.fromY(), ann.toX(), ann.toY());
						}
					}

					int fromX();

					int fromY();

					int toX();

					int toY();
				}

				/**
				 * A select area action - select a screen area relative to elem
				 */
				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				@Registration(DeclarativeAction.class)
				public @interface DragAndDropBy {
					public static class ConverterImpl
							implements Function<DragAndDropBy> {
						@Override
						public Story.Action apply(DragAndDropBy ann) {
							return new Story.Action.Ui.DragAndDropBy(ann.x(),
									ann.y());
						}
					}

					int x();

					int y();
				}
			}
		}

		/** Declarative locations */
		public interface Location {
			/*
			 * A marker - annotations registered at this key by this will be
			 * used to populate declarative Points
			 */
			public interface DeclarativeLocation {
			}

			@Registration.NonGenericSubtypes(Function.class)
			public interface Function<A extends Annotation>
					extends Registration.AllSubtypes {
				Story.Action.Location apply(A ann);
			}

			/** Define an xpath location */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			@Registration(DeclarativeLocation.class)
			public @interface Xpath {
				String[] value();

				public static class ConverterImpl implements Function<Xpath> {
					@Override
					public Story.Action.Location apply(Xpath ann) {
						return new Story.Action.Location.Xpath()
								.withText(Arrays.stream(ann.value())
										.collect(Collectors.joining()));
					}
				}
			}

			/** Reference marked location */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			@Registration(DeclarativeLocation.class)
			public @interface Marked {
				public static class ConverterImpl implements Function<Marked> {
					@Override
					public Story.Action.Location apply(Marked ann) {
						return new Story.Action.Location.Marked();
					}
				}
			}

			/** Define an URL location */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			@Registration(DeclarativeLocation.class)
			public @interface Url {
				String value();

				public static class ConverterImpl implements Function<Url> {
					@Override
					public Story.Action.Location apply(Url ann) {
						return new Story.Action.Location.Url()
								.withText(ann.value());
					}
				}
			}

			/** Reference the current focus */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			@Registration(DeclarativeLocation.class)
			public @interface CurrentFocus {
				public static class ConverterImpl
						implements Function<CurrentFocus> {
					@Override
					public Story.Action.Location apply(CurrentFocus ann) {
						return new Story.Action.Location.CurrentFocus();
					}
				}
			}
		}

		/** The point's label (for rendering in the UI or logs) */
		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Label {
			String value();
		}

		/**
		 * The point's description. If not present and a label is present, the
		 * label will be used
		 */
		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Description {
			String value();
		}

		/**
		 * Conditional execution attributes
		 */
		public interface Conditional {
			/**
			 * Child traversal will skip subsequent dep.resolution and actions
			 * if the conditional (test) child specified by value() returns
			 * false [and will not throw]
			 */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			public @interface ExitOkOnFalse {
				Class<? extends Story.Point> value();
			}

			/**
			 * <p>
			 * Skip this child if the attribute has a value
			 */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			public @interface SkipIf {
				Condition value();
			}

			/**
			 * <p>
			 * Skip this child if the attribute is unset
			 */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			public @interface SkipIfNot {
				Condition value();
			}
		}

		/**
		 * Conditional execution attributes
		 */
		public interface ContextModifier {
			/**
			 * Set a context attribute. This will be visible for the point and
			 * all child points (but *not* successors)
			 */
			@Retention(RetentionPolicy.RUNTIME)
			@Documented
			@Target({ ElementType.TYPE })
			@Repeatable(SetAttribute.Multiple.class)
			public @interface SetAttribute {
				Class<? extends Attribute<?>> key();

				Class<?> valueType() default String.class;

				String value();

				@Retention(RetentionPolicy.RUNTIME)
				@Documented
				@Target({ ElementType.TYPE })
				public @interface Multiple {
					SetAttribute[] value();
				}
			}
		}

		@Retention(RetentionPolicy.RUNTIME)
		@Documented
		@Target({ ElementType.TYPE })
		public @interface Condition {
			Class<? extends Attribute> attr() default Attribute.class;

			Class<? extends ContextEvaluator> evaluator() default ContextEvaluator.class;

			Device device() default Device.Desktop;
		}

		public interface ContextEvaluator {
			boolean test(TellerContext context);
		}
	}

	/**
	 * <p>
	 * Elements of a story. Progres characteristics are:
	 * <ul>
	 * <li>Specify an app location (url)
	 * <li>Specify a UI element (xpath)
	 * 
	 * <li>Perform a UI action
	 * <li>Perform a non-UI action
	 * <li>Record the screen, possibly animated
	 * <li>Specify a point id [for later reference]
	 * <li>Specify required {@link State} elements
	 * <li>Specify child Point elements
	 * </ul>
	 * <p>
	 * Commentary characteristics are:
	 * <ul>
	 * <li>Annotate a UI element
	 * </ul>
	 * <h3>Notes</h3>
	 * <ul>
	 * <li>Points which contain other points should not themselves perform
	 * actions (although they can define required states). The class structure
	 * -will- encourage this
	 * </ul>
	 * 
	 */
	@Registration(Point.class)
	public interface Point extends Registration.AllSubtypes {
		List<Class<? extends Story.State>> getRequires();

		List<? extends Point> getChildren();

		String getName();

		/**
		 * 
		 * @param context
		 * @return the Action (which will not be a subtype of Annotate)
		 */
		Story.Action getAction(TellerContext context);

		/**
		 * 
		 * @return the Annotate actions
		 */
		List<Story.Action.Annotate> getAnnotateActions();

		Class<? extends Feature> getFeature();

		Location getLocation();

		Conditional getConditional();

		String getLabel();

		String getDescription();

		List<Story.Decl.ContextModifier.SetAttribute> getContextAttributes();

		/*
		 * An aspect added to point/performers
		 */
		public interface BeforeChildren {
			void beforeChildren(Action.Context context) throws Exception;
		}
	}

	public interface Action {
		/*
		 * A code action.
		 */
		public interface Code extends Story.Action {
			void perform(Action.Context context) throws Exception;
		}

		public interface Environment extends Story.Action {
			public static class MarkDownloads implements Environment {
			}

			public static class AwaitNewDownload implements Environment {
				AwaitNewDownload(String newDownloadPathRegex) {
					this.newDownloadPathRegex = newDownloadPathRegex;
				}

				public String newDownloadPathRegex;
			}
		}

		/*
		 * <p>A directive to annotate the UI <p> By default, they're not enabled
		 * - an observer must set the {@link Enabled} attribute to true to
		 * enable
		 */
		public interface Annotate extends Story.Action {
			public interface Enabled extends Story.Attribute<Boolean> {
			}

			/**
			 * Highlight the located element
			 */
			public static class Highlight implements Annotate {
			}

			/**
			 * Display a caption relative to the located element
			 */
			public static class Caption implements Annotate {
			}

			/**
			 * Take a screenshot
			 */
			public static class Screenshot implements Annotate {
			}

			/**
			 * Clear all UI generated from {@link Annotate} subtypes
			 */
			public static class Clear implements Annotate {
			}

			/**
			 * Perform the three contained actions
			 */
			public static class HighlightScreenshotClear implements Annotate {
			}
		}

		/** A UI Location */
		public interface Location {
			public enum Axis {
				URL, DOCUMENT, MARK
			}

			Axis getAxis();

			String getText();

			abstract static class LocWithText implements Location {
				String text;

				public String getText() {
					return text;
				}

				public void setText(String text) {
					this.text = text;
				}

				public Location withText(String text) {
					setText(text);
					return this;
				}
			}

			public static class Xpath extends LocWithText {
				@Override
				public Axis getAxis() {
					return Axis.DOCUMENT;
				}
			}

			public static class CurrentFocus extends LocWithText {
				@Override
				public Axis getAxis() {
					return Axis.DOCUMENT;
				}
			}

			public static class Marked implements Location {
				@Override
				public Axis getAxis() {
					return Axis.MARK;
				}

				@Override
				public String getText() {
					return "[marked]";
				}
			}

			public static class Url extends LocWithText {
				@Override
				public Axis getAxis() {
					return Axis.URL;
				}
			}
		}

		/*
		 * A UI action.
		 */
		public interface Ui extends Story.Action {
			public interface CausesDomEvent {
			}

			default String text() {
				return null;
			}

			/**
			 * Click the located element
			 */
			public static class Click implements Ui, CausesDomEvent {
				public Click withRight(boolean right) {
					this.right = right;
					return this;
				}

				public Click withShift(boolean shift) {
					this.shift = shift;
					return this;
				}

				public boolean right;

				public boolean shift;
			}

			/**
			 * Hover over the located element
			 */
			public static class Hover implements Ui, CausesDomEvent {
			}

			/**
			 * Await the presence of the document locator
			 */
			public static class AwaitPresent implements Ui {
			}

			/**
			 * Await the overlap/intersection of the document locator with the
			 * DOM Selection (not implemented)
			 */
			public static class AwaitSelection implements Ui {
			}

			/**
			 * Scroll the located element into view
			 */
			public static class ScrollIntoView implements Ui {
			}

			/**
			 * Await the absence of the document locator
			 */
			public static class AwaitAbsent implements Ui {
			}

			/**
			 * Test for the presence of the document locator
			 */
			public static class TestPresent implements Ui {
			}

			/**
			 * Test for the absence of the document locator
			 */
			public static class TestAbsent implements Ui {
				public int resetIfPresent;

				public TestAbsent withRetestIfPresent(int resetIfPresent) {
					this.resetIfPresent = resetIfPresent;
					return this;
				}
			}

			public static class Go implements Ui {
			}

			public static class Get implements Ui {
			}

			public static class Refresh implements Ui {
			}

			abstract static class ActionWithText implements Ui {
				String text;

				public String getText() {
					return text;
				}

				public void setText(String text) {
					this.text = text;
				}

				public Ui withText(String text) {
					setText(text);
					return this;
				}
			}

			abstract static class ActionWithInt implements Ui {
				int value;

				public int getValue() {
					return value;
				}

				public void setValue(int value) {
					this.value = value;
				}

				public Ui withValue(int value) {
					setValue(value);
					return this;
				}
			}

			abstract static class ActionWithNameText extends ActionWithText {
				String name;

				public String getName() {
					return name;
				}

				public void setName(String name) {
					this.name = name;
				}

				public Ui withName(String name) {
					setName(name);
					return this;
				}
			}

			public static class Keys extends ActionWithText
					implements CausesDomEvent {
				boolean clear;

				SeleniumKeys constant;

				public SeleniumKeys getConstant() {
					return constant;
				}

				public boolean isClear() {
					return clear;
				}

				public Keys withConstant(SeleniumKeys value) {
					this.constant = value;
					return this;
				}

				public void setClear(boolean clear) {
					this.clear = clear;
				}

				public Keys withClear(boolean clear) {
					setClear(clear);
					return this;
				}
			}

			public static class Mark implements Ui {
			}

			public static class SelectByText extends ActionWithText
					implements CausesDomEvent {
			}

			public static class Wait extends ActionWithInt {
			}

			public static class SelectByValue extends ActionWithText
					implements CausesDomEvent {
			}

			public static class AwaitAttributePresent extends ActionWithText {
			}

			public static class TestAttributePresent extends ActionWithText {
			}

			public static class TestAttributeValue extends ActionWithNameText {
				public FilterOperator operator;
			}

			public static class AwaitAttributeValue extends ActionWithNameText {
				public FilterOperator operator;
			}

			public static class Script extends ActionWithText {
			}

			public static class ResizeViewport implements Ui {
				public ResizeViewport() {
				}

				public ResizeViewport(int width, int height, boolean maximise) {
					this.width = width;
					this.height = height;
					this.maximise = maximise;
				}

				public int width;

				public int height;

				public boolean maximise;
			}

			public static class SelectArea implements Ui {
				public int fromX;

				public int fromY;

				public int toX;

				public int toY;

				public SelectArea() {
				}

				SelectArea(int fromX, int fromY, int toX, int toY) {
					this.fromX = fromX;
					this.fromY = fromY;
					this.toX = toX;
					this.toY = toY;
				}
			}

			public static class DragAndDropBy implements Ui {
				public int x;

				public int y;

				public DragAndDropBy() {
				}

				DragAndDropBy(int x, int y) {
					this.x = x;
					this.y = y;
				}
			}

			public static class FocusWindow implements Ui {
			}

			public static class CloseWindow implements Ui {
			}
		}

		/*
		 * Provides context access to the story context during action
		 * performance
		 */
		public interface Context {
			default void log(String template, Object... args) {
				log(Level.INFO, template, args);
			}

			void log(Level level, String template, Object... args);

			LineCallback createLogCallback(Level warning);

			Visit getVisit();

			/**
			 * Returns a story-singleton PerformerResource object of type PR,
			 * with initialise() called (creating/initialising if need be)
			 * 
			 * @param <PR>
			 *            The PerformerResource type parameter
			 * @param clazz
			 *            The PerformerResource type
			 * @return The PerformerResource object
			 */
			<PR extends PerformerResource> PR
					performerResource(Class<PR> clazz);

			public interface PerformerResource {
				default void initialise(Context context) {
				}
			}

			<L extends Location> L getLocation(Axis axis);

			TellerContext tellerContext();

			<V> Attribute.Entry<V, Attribute<V>>
					getAttribute(Class<? extends Attribute<V>> clazz);

			default <V> Attribute.Entry<V, Attribute<V>> ensureAttribute(
					Class<? extends Attribute<V>> clazz,
					Supplier<V> defaultValueSupplier) {
				Entry<V, Attribute<V>> attribute = getAttribute(clazz);
				if (attribute.value == null) {
					attribute.value = defaultValueSupplier.get();
				}
				return attribute;
			}

			<V> void setAttribute(Class<? extends Attribute<V>> clazz, V value);

			void removeAttribute(Class<? extends Attribute<?>> clazz);
		}

		default Class<? extends Action> getActionClass() {
			return Reflections.at(this).provideAllImplementedInterfaces()
					.filter(intf -> Reflections.isAssignableFrom(Action.class,
							intf))
					.findFirst().get();
		}
	}

	/**
	 * <p>
	 * Traverses the points of a story. Implementation is (presumably) via
	 * SelectionTraversal. The Per-point characteristics are:
	 * <ul>
	 * <li>Resolve point dependencies
	 * <li>Perform point actions (see Point)
	 * <li>Perform child actions
	 * <li>
	 * </ul>
	 */
	public interface Teller {
	}

	/*
	 * Encapsulates conditional logic associated with a point
	 */
	public interface Conditional {
		Set<Class<? extends Point>> exitOkOnFalse();

		Set<Story.Decl.Condition> getSkipIf();

		Set<Story.Decl.Condition> getSkipIfNot();
	}
}
