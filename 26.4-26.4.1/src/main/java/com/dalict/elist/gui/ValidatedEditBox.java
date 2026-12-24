package com.dalict.elist.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;

import java.util.function.Predicate;

/**
 * EditBox that rejects any change which would leave an invalid value. Input is validated against
 * the prospective text before it is committed, so invalid edits never change the value, cursor,
 * selection, or trigger the responder.
 */
final class ValidatedEditBox extends EditBox {
    private final Predicate<String> validator;
    private int maxLength = 32;
    private int trackedHighlightPos;

    ValidatedEditBox(Font font, int width, int height, Component message, Predicate<String> validator) {
        super(font, 0, 0, width, height, message);

        this.validator = validator;
    }

    @Override
    public void setMaxLength(int maxLength) {
        super.setMaxLength(maxLength);
        this.maxLength = maxLength;
    }

    @Override
    public void setHighlightPos(int highlightPos) {
        super.setHighlightPos(highlightPos);
        this.trackedHighlightPos = Math.max(0, Math.min(highlightPos, getValue().length()));
    }

    @Override
    public void insertText(String text) {
        if (text == null) return;

        String current = getValue();
        int cursor = getCursorPosition();
        int selectionStart = Math.min(cursor, trackedHighlightPos);
        int selectionEnd = Math.max(cursor, trackedHighlightPos);
        int available = maxLength - current.length() + (selectionEnd - selectionStart);
        if (available <= 0) return;

        String filtered = StringUtil.filterText(text);
        if (filtered.length() > available) {
            int limit = available;
            if (Character.isHighSurrogate(filtered.charAt(limit - 1))) limit--;
            filtered = filtered.substring(0, limit);
        }

        String candidate = current.substring(0, selectionStart) + filtered + current.substring(selectionEnd);
        if (!validator.test(candidate)) return;

        super.insertText(text);
    }
}
