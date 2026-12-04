# Review of the Implemented GUI

These are changes found during AI-assisted implementation review. They are not claims that the students personally found or directed them.

## Complete note reading

The first working notes UI showed shortened list previews. A user could only read the full note by opening its edit form. This made reading and editing unnecessarily dependent.

The revised Reading notes tab contains a list and a separate read-only, wrapped full-text preview. Selecting a note displays its complete text without entering edit mode. `GuiWorkflowTest.operatesRealSwingLibraryAndPersistsUserActions` checks the selected preview. The initial missing-preview test failed, and the updated desktop workflow passed. Change: commit `cd23017`.

## Long error messages in editors

The first error label rendered long database errors on one line, extending beyond the editor width. A headful regression test failed with `Long errors must wrap inside the editor` before the correction.

The error label now uses a bounded HTML text width and wraps the message within the editor. It continues to preserve the draft and enables retry. `GuiSmokeTest.longStorageErrorFitsEditorWidth` verifies the width, and `failedStorageRetainsDraftAndEnablesRetry` verifies draft preservation. Fix: commit `6a0b3f2`.

## Screenshot evidence

`screenshots/library-1280.png` and `screenshots/library-1366.png` were produced by printing the real, visible Swing content pane during a desktop workflow test. This method avoids including unrelated windows that cover the application. They are actual Swing rendering, not mockups or a replacement HTML interface.

The notes and error changes are technical review records. Student-authored explanations of their own judgement belong in report sections 1.2 and 2.2.
