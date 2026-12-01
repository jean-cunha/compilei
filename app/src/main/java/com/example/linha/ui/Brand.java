package com.example.linha.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import com.example.linha.R;

/** A marca "compilei" com o "i" final em verde. */
public final class Brand {

    public static final int GREEN = Color.parseColor("#3DDC97");

    private Brand() {
    }

    public static CharSequence wordmark(Context context) {
        SpannableString brand = new SpannableString(context.getString(R.string.brand_name));
        brand.setSpan(new ForegroundColorSpan(GREEN), brand.length() - 1, brand.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return brand;
    }
}
