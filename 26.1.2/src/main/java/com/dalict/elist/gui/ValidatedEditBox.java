package com.dalict.elist.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.function.Predicate;

/**
 * EditBox that rejects any change which would leave an invalid value. Everything typed or pasted
 * goes through insertText, so this is enough to keep the field clean.
 */
final class ValidatedEditBox extends EditBox {
    private final Predicate<String> validator;

    ValidatedEditBox(Font font, int width, int height, Component message, Predicate<String> validator) {
        super(font, 0, 0, width, height, message);

        this.validator = validator;
    }

    @Override
    public void insertText(String text) {
        String before = getValue();
        super.insertText(text);

        if (!validator.test(getValue())) setValue(before);
    }
}
