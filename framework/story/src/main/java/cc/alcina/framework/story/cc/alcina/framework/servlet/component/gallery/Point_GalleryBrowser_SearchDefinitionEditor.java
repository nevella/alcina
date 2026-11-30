package cc.alcina.framework.story.cc.alcina.framework.servlet.component.gallery;

import cc.alcina.framework.common.client.meta.Feature;
import cc.alcina.framework.gwt.client.story.SeleniumKeys;
import cc.alcina.framework.gwt.client.story.Story.Decl;
import cc.alcina.framework.gwt.client.story.Waypoint;
import cc.alcina.framework.gwt.client.story.Waypoints;
import cc.alcina.framework.meta.cc.alcina.framework.gwt.client.dirndl.model.search.Feature_Dirndl_SearchDefinitionEditor;

/*
 * This tests the SearchDefinitionEditor gallery page. Each child resets the
 * initial state
 */
@Decl.Child(Point_GalleryBrowser_SearchDefinitionEditor._DefinitionOperator.class)
@Decl.Child(Point_GalleryBrowser_SearchDefinitionEditor._DefinitionEditor.class)
@Decl.Child(Point_GalleryBrowser_SearchDefinitionEditor._CriterionSelectDelete.class)
@Decl.Child(Point_GalleryBrowser_SearchDefinitionEditor._HintBehavior.class)
@Decl.Child(Point_GalleryBrowser_SearchDefinitionEditor._CriterionDeleteWithKeyboard.class)
@Feature.Ref(Feature_Dirndl_SearchDefinitionEditor.class)
public class Point_GalleryBrowser_SearchDefinitionEditor extends Waypoint {
	static final String XPATH_CREATED_FROM_TITLE = "//search-definition-editor//searchable[@criterion-class='CreatedFromCriterion']/name";

	static final String XPATH_CREATED_FROM_INPUT = "//search-definition-editor//searchable[@criterion-class='CreatedFromCriterion']//input";

	static final String XPATH_CREATED_FROM_OPERATOR = "//search-definition-editor//searchable[@criterion-class='CreatedFromCriterion']//operator";

	static final String XPATH_CURSOR_TARGET = "//search-definition-editor//suggesting-node";

	static final String XPATH_EDIT_AREA = "//search-definition-editor//edit";

	static final String XPATH_GO_BUTTON_DISABLED = "//search-definition-editor//button[.='Go'][@disabled='true']";

	static final String XPATH_OVERLAY = "//overlay[contains(@class,'choices-editor-multiple')]";

	static final String _REL_CHOICE_MUTATIONS = "//suggestion[contains(.,'mutations')]";

	static final String XPATH_SELECT = "//search-definition-editor//searchable//select";

	@Decl.Require(Story_GalleryBrowser.State.Home.class)
	@Decl.Child(Point_GalleryBrowser_Home.ToSearchDefinitionEditor.class)
	static class _Reset extends Waypoint {
	}

	@Decl.Child(_Reset.class)
	@Decl.Child(_DefinitionOperator.ClickCreatedFromOperator.class)
	public static class _DefinitionOperator extends Waypoint {
		@Decl.Location.Xpath(XPATH_CREATED_FROM_OPERATOR)
		@Decl.Action.UI.Click
		static class ClickCreatedFromOperator extends Waypoint {
		}
	}

	@Decl.Location.Xpath(XPATH_EDIT_AREA)
	@Decl.Action.UI.SelectArea(fromX = 300, fromY = -5, toX = 340, toY = 10)
	static class _ClickEditArea extends Waypoint {
	}

	@Decl.Child(_Reset.class)
	@Decl.Child(_ClickEditArea.class)
	public static class _HintBehavior extends Waypoint {
	}

	@Decl.Child(_Reset.class)
	@Decl.Child(_CriterionSelectDelete.ClickCreatedFrom.class)
	@Decl.Child(Waypoints.Debug.class)
	@Decl.Child(Waypoints.SendKeyDelete.class)
	@Decl.Child(_CriterionSelectDelete.AwaitCreatedFromAbsent.class)
	/*
	 * restore
	 */
	public static class _CriterionSelectDelete extends Waypoint {
		@Decl.Location.Xpath(XPATH_CREATED_FROM_TITLE)
		@Decl.Action.UI.Click
		static class ClickCreatedFrom extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_CREATED_FROM_TITLE)
		@Decl.Action.UI.AwaitAbsent
		static class AwaitCreatedFromAbsent extends Waypoint {
		}
	}

	@Decl.Child(_Reset.class)
	@Decl.Child(_ClickEditArea.class)
	@Decl.Child(Waypoints.Wait250.class)
	@Decl.Child(Waypoints.SendKeyBackspace.class)
	/*
	 * also checks overlay repositioning
	 */
	public static class _CriterionDeleteWithKeyboard extends Waypoint {
	}

	@Decl.Child(_Reset.class)
	@Decl.Child(_DefinitionEditor.ClickCreatedFrom.class)
	/*
	 * ensure at start of date inpuut
	 */
	@Decl.Child(Waypoints.SendKeyLeftArrow.class)
	@Decl.Child(Waypoints.SendKeyLeftArrow.class)
	/*
	 * note that if current date is '0x/mm/yyyy', entering '01-aa-bbbb' will
	 * reset everything so a date of say '11-11-2025' is required (no leading
	 * zeroes)
	 */
	@Decl.Child(_DefinitionEditor.SetCreatedFromText.class)
	@Decl.Child(_DefinitionEditor.EnterOnCreatedFromText.class)
	@Decl.Child(_DefinitionEditor.TestFocusIsCursorTarget.class)
	@Decl.Child(_DefinitionEditor.AwaitOverlay.class)
	@Decl.Child(_DefinitionEditor.SelectCriterion.class)
	@Decl.Child(_DefinitionEditor.ClickMutations.class)
	@Decl.Child(_DefinitionEditor.AwaitSelectFocus.class)
	@Decl.Child(_DefinitionEditor.SelectTrue.class)
	@Decl.Child(_DefinitionEditor.TestGoButtonIsEnabled.class)
	/*
	 * temp, until we sort the select ui commit/focus
	 */
	// @Decl.Child(_DefinitionEditor.EnterOnCurrentFocus.class)
	@Decl.Child(_DefinitionEditor.ClickCreatedFrom.class)
	@Decl.Child(_DefinitionEditor.EnterOnCreatedFromText.class)
	@Decl.Child(_DefinitionEditor.EnterOnCurrentFocus.class)
	@Decl.Child(_DefinitionEditor.TestGoButtonIsDisabled.class)
	public static class _DefinitionEditor extends Waypoint {
		@Decl.Location.Xpath(XPATH_CREATED_FROM_INPUT)
		@Decl.Action.UI.Click
		static class ClickCreatedFrom extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_CREATED_FROM_INPUT)
		@Decl.Location.CurrentFocus
		@Decl.Action.UI.Keys("11-11-2025")
		static class SetCreatedFromText extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_CREATED_FROM_INPUT)
		@Decl.Location.CurrentFocus
		@Decl.Action.UI.Keys("11-11-2024")
		static class SetCreatedFromText2 extends Waypoint {
		}

		@Feature.Parent(Feature_Dirndl_SearchDefinitionEditor._EnterBehaviour.class)
		@Decl.Location.CurrentFocus
		@Decl.Action.UI.KeyConstant(SeleniumKeys.ENTER)
		static class EnterOnCreatedFromText extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_CURSOR_TARGET)
		@Decl.Action.UI.AwaitPresent
		static class TestFocusIsCursorTarget extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_OVERLAY)
		@Decl.Action.UI.AwaitPresent
		static class AwaitOverlay extends Waypoint {
		}

		@Decl.Location.CurrentFocus
		@Decl.Action.UI.Keys("i")
		static class SelectCriterion extends Waypoint {
		}

		@Decl.Location.Xpath({ XPATH_OVERLAY, _REL_CHOICE_MUTATIONS })
		@Decl.Action.UI.Click
		static class ClickMutations extends Waypoint {
		}

		@Decl.Location.Xpath({ XPATH_SELECT })
		@Decl.Action.UI.AwaitPresent
		static class AwaitSelectFocus extends Waypoint {
		}

		@Decl.Location.CurrentFocus
		@Decl.Action.UI.Keys("t")
		static class SelectTrue extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_GO_BUTTON_DISABLED)
		@Decl.Action.UI.AwaitAbsent
		static class TestGoButtonIsEnabled extends Waypoint {
		}

		/*
		 * sends to current focus
		 */
		@Decl.Location.CurrentFocus
		@Decl.Action.UI.KeyConstant(SeleniumKeys.ENTER)
		static class EnterOnCurrentFocus extends Waypoint {
		}

		@Decl.Location.Xpath(XPATH_GO_BUTTON_DISABLED)
		@Decl.Action.UI.AwaitPresent
		static class TestGoButtonIsDisabled extends Waypoint {
		}
	}
}
