package net.rolibrt.itp_notifier;

import android.content.Context;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;

import com.google.android.material.button.MaterialButton;

/**
 * A button of the classic look whose label never breaks inside a word (in Hungarian "Beállítások"
 * broke into "Beállításo / k"). When the longest word does not fit on one line, the text gets
 * smaller, down to 11sp; lines still break between words. A label that fits keeps the text size of
 * the layout.
 */
public class WordFitButton extends MaterialButton {

    private static final float MIN_TEXT_SP = 11f;
    private static final float STEP_SP = 0.5f;

    private final TextPaint measurePaint = new TextPaint();
    private float layoutTextSize; // px, the size of the layout or of the last setTextSize()

    public WordFitButton(Context context) {
        super(context);
        layoutTextSize = getTextSize();
    }

    public WordFitButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        layoutTextSize = getTextSize();
    }

    public WordFitButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        layoutTextSize = getTextSize();
    }

    @Override
    public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        layoutTextSize = getTextSize();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && width > 0 && getText() != null) {
            float space = width - getCompoundPaddingLeft() - getCompoundPaddingRight();
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            float minSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MIN_TEXT_SP, metrics);
            float step = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, STEP_SP, metrics);
            measurePaint.set(getPaint());
            float size = TextFit.largestSizeWithoutBrokenWords(getText().toString(), layoutTextSize,
                    minSize, step, space, (word, textSize) -> {
                        measurePaint.setTextSize(textSize);
                        return measurePaint.measureText(word);
                    });
            if (size != getTextSize()) {
                super.setTextSize(TypedValue.COMPLEX_UNIT_PX, size); // not this.setTextSize: keep layoutTextSize
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
