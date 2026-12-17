package com.termux.view.textselection;

import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;
import android.view.MotionEvent;

import androidx.annotation.Nullable;

import com.termux.terminal.TerminalContent;
import com.termux.terminal.WcWidth;
import com.termux.view.TerminalView;

public class TextSelectionCursorController implements CursorController {

    private final TerminalView terminalView;
    private final TextSelectionHandleView mStartHandle, mEndHandle;
    private String mStoredSelectedText;
    private boolean mIsSelectingText = false;
    private long mShowStartTime = System.currentTimeMillis();

    private int mSelX1 = -1, mSelX2 = -1, mSelY1 = -1, mSelY2 = -1;

    /** Ids used by the floating Compose selection menu. */
    public static final int ACTION_COPY = 1;
    public static final int ACTION_PASTE = 2;
    public static final int ACTION_MORE = 3;

    public TextSelectionCursorController(TerminalView terminalView) {
        this.terminalView = terminalView;
        mStartHandle = new TextSelectionHandleView(terminalView, this, TextSelectionHandleView.LEFT);
        mEndHandle = new TextSelectionHandleView(terminalView, this, TextSelectionHandleView.RIGHT);
    }

    @Override
    public void show(MotionEvent event) {
        setInitialTextSelectionPosition(event);
        mStartHandle.positionAtCursor(mSelX1, mSelY1, true);
        mEndHandle.positionAtCursor(mSelX2 + 1, mSelY2, true);

        mShowStartTime = System.currentTimeMillis();
        mIsSelectingText = true;
        terminalView.notifyTextSelectionActionsChanged(true);
    }

    @Override
    public boolean hide() {
        if (!isActive()) return false;

        // prevent hide calls right after a show call, like long pressing the down key
        // 300ms seems long enough that it wouldn't cause hide problems if action button
        // is quickly clicked after the show, otherwise decrease it
        if (System.currentTimeMillis() - mShowStartTime < 300) {
            return false;
        }

        mStartHandle.hide();
        mEndHandle.hide();

        mSelX1 = mSelY1 = mSelX2 = mSelY2 = -1;
        mIsSelectingText = false;
        terminalView.notifyTextSelectionActionsChanged(false);

        return true;
    }

    @Override
    public void render() {
        if (!isActive()) return;

        mStartHandle.positionAtCursor(mSelX1, mSelY1, false);
        mEndHandle.positionAtCursor(mSelX2 + 1, mSelY2, false);

        terminalView.notifyTextSelectionActionsChanged(true);
    }

    public void setInitialTextSelectionPosition(MotionEvent event) {
        int[] columnAndRow = terminalView.getColumnAndRow(event, true);
        mSelX1 = mSelX2 = columnAndRow[0];
        mSelY1 = mSelY2 = columnAndRow[1];

        TerminalContent terminalContent = terminalView.getTerminalContent();
        if (isWhitespaceCell(terminalContent, mSelX1, mSelY1)) {
            return;
        }

        while (mSelX1 > 0 && !isWhitespaceCell(terminalContent, mSelX1 - 1, mSelY1)) {
            mSelX1--;
        }
        while (mSelX2 < terminalContent.getColumns() - 1 && !isWhitespaceCell(terminalContent, mSelX2 + 1, mSelY1)) {
            mSelX2++;
        }
    }

    private boolean isWhitespaceCell(TerminalContent terminalContent, int column, int row) {
        String cellText = terminalContent.getSelectedText(column, row, column, row);
        if (TextUtils.isEmpty(cellText)) {
            return true;
        }

        for (int index = 0; index < cellText.length(); ) {
            int codePoint = cellText.codePointAt(index);
            if (!Character.isWhitespace(codePoint)) {
                return false;
            }
            index += Character.charCount(codePoint);
        }

        return true;
    }
    
    /**
     * Perform a text selection action triggered from the floating Compose selection menu.
     *
     * @param action One of {@link #ACTION_COPY}, {@link #ACTION_PASTE} or {@link #ACTION_MORE}.
     */
    public void performSelectionAction(int action) {
        if (!isActive()) {
            // Fix issue where the dialog is pressed while being dismissed.
            return;
        }

        switch (action) {
            case ACTION_COPY:
                String selectedText = getSelectedText();
                terminalView.mTermSession.onCopyTextToClipboard(selectedText);
                terminalView.stopTextSelectionMode();
                break;
            case ACTION_PASTE:
                terminalView.stopTextSelectionMode();
                terminalView.mTermSession.onPasteTextFromClipboard();
                break;
            case ACTION_MORE:
                // We first store the selected text in case TerminalViewClient needs the
                // selected text before MORE button was pressed since we are going to
                // stop selection mode
                mStoredSelectedText = getSelectedText();
                // The text selection needs to be stopped before showing context menu,
                // otherwise handles will show above popup
                terminalView.stopTextSelectionMode();
                break;
        }
    }

    /**
     * Store the current selection and stop selection mode, so the caller can show its own
     * floating "More" actions list instead of the platform context menu.
     */
    public void storeSelectionAndStop() {
        if (!isActive()) return;
        mStoredSelectedText = getSelectedText();
        terminalView.stopTextSelectionMode();
    }

    /** Whether the clipboard currently holds a primary clip that can be pasted. */
    public boolean canPaste() {
        ClipboardManager clipboard = (ClipboardManager) terminalView.getContext()
            .getSystemService(Context.CLIPBOARD_SERVICE);
        return clipboard != null && clipboard.hasPrimaryClip();
    }

    /**
     * Fill [out] with the window-space rectangle relative to the terminal view that should be
     * used to anchor the floating selection menu, mirroring the old floating ActionMode anchor.
     */
    public void getSelectionMenuAnchorRect(int[] out) {
        // Translate absolute terminal rows into viewport rows so the menu tracks scrollback.
        final int topRow = terminalView.getTopRow();
        final int lineSpacing = terminalView.mRenderer.getFontLineSpacing();
        int x1 = Math.round(mSelX1 * terminalView.mRenderer.getFontWidth());
        int x2 = Math.round(mSelX2 * terminalView.mRenderer.getFontWidth());
        int y1 = (mSelY1 - 1 - topRow) * lineSpacing;
        int y2 = (mSelY2 + 1 - topRow) * lineSpacing;

        if (x1 > x2) {
            int tmp = x1;
            x1 = x2;
            x2 = tmp;
        }

        int[] location = new int[2];
        terminalView.getLocationInWindow(location);

        int top = y1 + location[1];
        int bottom = y2 + location[1];
        int terminalTop = location[1];
        int terminalBottom = terminalView.getBottom() + location[1];
        if (top < terminalTop) top = terminalTop;
        if (bottom < terminalTop) bottom = terminalTop;
        if (top > terminalBottom) top = terminalBottom;
        if (bottom > terminalBottom) bottom = terminalBottom;

        out[0] = location[0] + x1;
        out[1] = top;
        out[2] = location[0] + x2;
        out[3] = bottom;
    }

    @Override
    public void updatePosition(TextSelectionHandleView handle, int x, int y) {
        // Dragging a handle means the user wants to act on the new selection, so re-enable the
        // floating menu even if it was dismissed by an outside tap.
        terminalView.clearFloatingTextSelectionMenuSuppression();
        TerminalContent terminalContent = terminalView.getTerminalContent();
        final int scrollRows = terminalContent.getActiveRows() - terminalContent.getRows();
        if (handle == mStartHandle) {
            mSelX1 = terminalView.getCursorX(x);
            mSelY1 = terminalView.getCursorY(y);
            if (mSelX1 < 0) {
                mSelX1 = 0;
            }

            if (mSelY1 < -scrollRows) {
                mSelY1 = -scrollRows;

            } else if (mSelY1 > terminalContent.getRows() - 1) {
                mSelY1 = terminalContent.getRows() - 1;

            }

            if (mSelY1 > mSelY2) {
                mSelY1 = mSelY2;
            }
            if (mSelY1 == mSelY2 && mSelX1 > mSelX2) {
                mSelX1 = mSelX2;
            }

            if (!terminalContent.isAlternateBufferActive()) {
                int topRow = terminalView.getTopRow();

                if (mSelY1 <= topRow) {
                    topRow--;
                    if (topRow < -scrollRows) {
                        topRow = -scrollRows;
                    }
                } else if (mSelY1 >= topRow + terminalContent.getRows()) {
                    topRow++;
                    if (topRow > 0) {
                        topRow = 0;
                    }
                }

                terminalView.setTopRow(topRow);
            }

            mSelX1 = getValidCurX(terminalContent, mSelY1, mSelX1);

        } else {
            mSelX2 = terminalView.getCursorX(x);
            mSelY2 = terminalView.getCursorY(y);
            if (mSelX2 < 0) {
                mSelX2 = 0;
            }

            if (mSelY2 < -scrollRows) {
                mSelY2 = -scrollRows;
            } else if (mSelY2 > terminalContent.getRows() - 1) {
                mSelY2 = terminalContent.getRows() - 1;
            }

            if (mSelY1 > mSelY2) {
                mSelY2 = mSelY1;
            }
            if (mSelY1 == mSelY2 && mSelX1 > mSelX2) {
                mSelX2 = mSelX1;
            }

            if (!terminalContent.isAlternateBufferActive()) {
                int topRow = terminalView.getTopRow();

                if (mSelY2 <= topRow) {
                    topRow--;
                    if (topRow < -scrollRows) {
                        topRow = -scrollRows;
                    }
                } else if (mSelY2 >= topRow + terminalContent.getRows()) {
                    topRow++;
                    if (topRow > 0) {
                        topRow = 0;
                    }
                }

                terminalView.setTopRow(topRow);
            }

            mSelX2 = getValidCurX(terminalContent, mSelY2, mSelX2);
        }

        terminalView.invalidate();
    }

    private int getValidCurX(TerminalContent terminalContent, int cy, int cx) {
        String line = terminalContent.getSelectedText(0, cy, cx, cy);
        if (!TextUtils.isEmpty(line)) {
            int col = 0;
            for (int i = 0, len = line.length(); i < len; i++) {
                char ch1 = line.charAt(i);
                if (ch1 == 0) {
                    break;
                }

                int wc;
                if (Character.isHighSurrogate(ch1) && i + 1 < len) {
                    char ch2 = line.charAt(++i);
                    wc = WcWidth.width(Character.toCodePoint(ch1, ch2));
                } else {
                    wc = WcWidth.width(ch1);
                }

                final int cend = col + wc;
                if (cx > col && cx < cend) {
                    return cend;
                }
                if (cend == col) {
                    return col;
                }
                col = cend;
            }
        }
        return cx;
    }

    public void decrementYTextSelectionCursors(int decrement) {
        mSelY1 -= decrement;
        mSelY2 -= decrement;
    }

    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    public void onTouchModeChanged(boolean isInTouchMode) {
        if (!isInTouchMode) {
            terminalView.stopTextSelectionMode();
        }
    }

    @Override
    public void onDetached() {
    }

    @Override
    public boolean isActive() {
        return mIsSelectingText;
    }

    public void getSelectors(int[] sel) {
        if (sel == null || sel.length != 4) {
            return;
        }

        sel[0] = mSelY1;
        sel[1] = mSelY2;
        sel[2] = mSelX1;
        sel[3] = mSelX2;
    }

    /** Get the currently selected text. */
    public String getSelectedText() {
        return terminalView.getTerminalContent().getSelectedText(mSelX1, mSelY1, mSelX2, mSelY2);
    }

    /** Get the selected text stored before "MORE" button was pressed on the context menu. */
    @Nullable
    public String getStoredSelectedText() {
        return mStoredSelectedText;
    }

    /** Unset the selected text stored before "MORE" button was pressed on the context menu. */
    public void unsetStoredSelectedText() {
        mStoredSelectedText = null;
    }

    /**
     * @return true if this controller is currently used to move the start selection.
     */
    public boolean isSelectionStartDragged() {
        return mStartHandle.isDragging();
    }

    /**
     * @return true if this controller is currently used to move the end selection.
     */
    public boolean isSelectionEndDragged() {
        return mEndHandle.isDragging();
    }

}
