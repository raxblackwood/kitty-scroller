"""Generates the paywall layout pair from one template so both themes keep identical ids and view types.
    python tools/gen_paywall_layouts.py
Edit this script, not the generated dialog_paywall*.xml files.
"""
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "app/src/main/res"

THEMES = {
    "dialog_paywall.xml": dict(
        sheet="@drawable/bg_pixel_dark_dialog", handle="@color/pixel_dark_stroke",
        title_font="@font/silkscreen_bold", title_size="20sp", title_bold="",
        ink="@color/pixel_dark_ink_bright", soft="@color/pixel_dark_ink_muted",
        body_font="@font/bricolage_grotesque",
        card1="@drawable/bg_pixel_dark_hero_card", card2="@drawable/bg_pixel_dark_hero_card",
        eyebrow1="@color/pixel_dark_awning_yellow", eyebrow2="@color/pixel_dark_accent_mint",
        label_font="@font/silkscreen_bold", label_caps='\n                android:textAllCaps="true"',
        badge_bg="@drawable/bg_pixel_dark_input_box", badge1="@color/pixel_dark_awning_yellow", badge2="@color/pixel_dark_accent_mint",
        sticker_bg="@drawable/bg_pixel_dark_cat_shelf",
        btn="@drawable/bg_pixel_dark_btn_action", btn_text="@color/pixel_dark_bg", btn_font="@font/silkscreen_bold", btn_size="12.5sp",
        toggle="@drawable/bg_pixel_dark_plan_toggle", toggle_text="@color/pixel_dark_plan_toggle_text",
        link="@color/pixel_dark_awning_yellow",
    ),
    "dialog_paywall_light.xml": dict(
        sheet="@drawable/bg_sticker_dialog_paper", handle="@color/sticker_ink_muted",
        title_font="@font/bricolage_grotesque", title_size="24sp", title_bold='\n            android:textStyle="bold"',
        ink="@color/sticker_ink", soft="@color/sticker_ink_soft",
        body_font="@font/bricolage_grotesque",
        card1="@drawable/bg_sticker_card_yellow", card2="@drawable/bg_sticker_card_mint",
        eyebrow1="@color/sticker_ink", eyebrow2="@color/sticker_ink",
        label_font="@font/bricolage_grotesque", label_caps="",
        badge_bg="@drawable/bg_sticker_pill_dark", badge1="@color/sticker_paper", badge2="@color/sticker_paper",
        sticker_bg="@drawable/bg_sticker_input_box",
        btn="@drawable/bg_sticker_pill_dark", btn_text="@color/sticker_paper", btn_font="@font/bricolage_grotesque", btn_size="15sp",
        toggle="@drawable/bg_sticker_plan_toggle", toggle_text="@color/sticker_plan_toggle_text",
        link="@color/sticker_ink",
    ),
}

CATS = ["tabby", "saturn", "rolex", "salmon", "katrina", "toni", "cypher"]


def sticker(cat, i, t):
    # Padding, not margins: with weightSum 4 every icon is then exactly a quarter of the shelf in both rows
    margin = '\n                    android:paddingStart="4dp"\n                    android:paddingEnd="4dp"'
    # Every loaf shares one 258x216 pixel grid, so all cats render the same size
    # (Toni and Cypher loaves come from tools/make_pixel_loaves.py)
    art = f"kitty_{cat}_pixel_loaf" if cat in ("toni", "cypher") else f"kitty_{cat}_loaf"
    return f'''
                <ImageView
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:adjustViewBounds="true"{margin}
                    android:contentDescription="{cat.capitalize()}"
                    android:src="@drawable/{art}" />'''


def card(t, n, card_id, label, badge_id, badge_text, heading, body, extra, btn_id, btn_text):
    return f'''
        <LinearLayout
            android:id="@+id/{card_id}"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="14dp"
            android:background="{t['card' + n]}"
            android:orientation="vertical"
            android:paddingStart="16dp"
            android:paddingEnd="16dp"
            android:paddingTop="16dp"
            android:paddingBottom="20dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:gravity="center_vertical"
                android:orientation="horizontal">

                <TextView
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:text="{label}"
                    android:textColor="{t['eyebrow' + n]}"
                    android:textSize="12sp"
                    android:textStyle="bold"
                    android:fontFamily="{t['label_font']}" />

                <TextView
                    android:id="@+id/{badge_id}"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:background="{t['badge_bg']}"
                    android:paddingStart="10dp"
                    android:paddingEnd="10dp"
                    android:paddingTop="4dp"
                    android:paddingBottom="4dp"
                    android:text="{badge_text}"
                    android:textColor="{t['badge' + n]}"
                    android:textSize="11sp"
                    android:textStyle="bold"{t['label_caps']}
                    android:fontFamily="{t['label_font']}" />
            </LinearLayout>

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="8dp"
                android:text="{heading}"
                android:textColor="{t['ink']}"
                android:textSize="18sp"
                android:textStyle="bold"
                android:fontFamily="@font/bricolage_grotesque" />
{extra}
            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="10dp"
                android:text="{body}"
                android:textColor="{t['soft'] if n == '1' and t['card1'].endswith('hero_card') or n == '2' and t['card2'].endswith('hero_card') else t['ink']}"
                android:textSize="13.5sp"
                android:lineSpacingExtra="3dp"
                android:fontFamily="{t['body_font']}" />
{{toggle{n}}}
            <TextView
                android:id="@+id/{btn_id}"
                android:layout_width="match_parent"
                android:layout_height="50dp"
                android:layout_marginTop="14dp"
                android:gravity="center"
                android:text="{btn_text}"
                android:textColor="{t['btn_text']}"
                android:textSize="{t['btn_size']}"
                android:textStyle="bold"
                android:background="{t['btn']}"
                android:fontFamily="{t['btn_font']}"
                android:clickable="true"
                android:focusable="true" />
        </LinearLayout>
'''


def toggle_btn(t, view_id, text, first):
    margin = 'android:layout_marginEnd="4dp"' if first else 'android:layout_marginStart="4dp"'
    return f'''
                <TextView
                    android:id="@+id/{view_id}"
                    android:layout_width="0dp"
                    android:layout_height="42dp"
                    android:layout_weight="1"
                    {margin}
                    android:gravity="center"
                    android:text="{text}"
                    android:textColor="{t['toggle_text']}"
                    android:textSize="13sp"
                    android:textStyle="bold"
                    android:background="{t['toggle']}"
                    android:fontFamily="@font/bricolage_grotesque"
                    android:clickable="true"
                    android:focusable="true" />'''


def link(t, view_id, text):
    return f'''
            <TextView
                android:id="@+id/{view_id}"
                android:layout_width="0dp"
                android:layout_height="48dp"
                android:layout_weight="1"
                android:gravity="center"
                android:text="{text}"
                android:textColor="{t['link']}"
                android:textSize="13.5sp"
                android:textStyle="bold"
                android:fontFamily="@font/bricolage_grotesque"
                android:background="?attr/selectableItemBackground"
                android:clickable="true"
                android:focusable="true" />'''


for name, t in THEMES.items():
    # Rows of 4 with weightSum 4, so a short last row keeps the same icon size and sits centred
    rows = ''.join(f'''
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"{'' if r == 0 else chr(10) + '                    android:layout_marginTop="6dp"'}
                    android:gravity="center_horizontal"
                    android:weightSum="4"
                    android:orientation="horizontal">{''.join(sticker(c, i, t) for i, c in enumerate(CATS[r:r + 4]))}
                </LinearLayout>''' for r in range(0, len(CATS), 4))
    stickers = f'''
            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="12dp"
                android:background="{t['sticker_bg']}"
                android:padding="10dp"
                android:orientation="vertical">{rows}
            </LinearLayout>
'''
    c1 = card(t, "1", "cardCosmetics", "All-cats pack", "tvCosmeticsPriceBadge", "$2.50 one-time",
              "Unlock every premium cat", "Pay once and keep every premium cat, including new ones as they arrive, on any Android phone signed in to your Google account.",
              stickers, "btnBuyCosmetics", "Unlock all cats for $2.50").replace("{toggle1}", "")
    toggles = f'''
            <TextView
                android:id="@+id/tvParentalTrialBadge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="10dp"
                android:text="First 3 days free, then renews automatically"
                android:textColor="{t['ink'] if t['card2'].endswith('mint.xml') or 'sticker' in t['card2'] else t['eyebrow2']}"
                android:textSize="13sp"
                android:textStyle="bold"
                android:fontFamily="@font/bricolage_grotesque"
                android:visibility="gone" />

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="14dp"
                android:orientation="horizontal">{toggle_btn(t, "btnPlanMonthly", "Monthly", True)}{toggle_btn(t, "btnPlanAnnual", "Yearly, save 17%", False)}
            </LinearLayout>
'''
    c2 = card(t, "2", "cardParental", "Guardian alerts", "tvParentalPriceBadge", "$3.00 / mo",
              "Know when protection is switched off",
              "• Instant alert if Clawse is uninstalled or its admin is turned off\\n• Check-ins every 15 minutes, so a phone that goes quiet is noticed too\\n• Sent to the guardian\\'s linked phone, or to a webhook or ntfy topic",
              "", "btnBuyParental", "Subscribe for $3.00 / mo").replace("{toggle2}", toggles)
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generated pair: dialog_paywall.xml (8-Bit Arcade) and dialog_paywall_light.xml (Sticker Pop)
     must keep identical ids and view types, PaywallBottomSheetDialog binds both with one binding class. -->
<androidx.core.widget.NestedScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:background="{t['sheet']}">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:paddingStart="20dp"
        android:paddingEnd="20dp"
        android:paddingTop="12dp"
        android:paddingBottom="28dp">

        <View
            android:layout_width="38dp"
            android:layout_height="4dp"
            android:layout_gravity="center_horizontal"
            android:layout_marginTop="6dp"
            android:layout_marginBottom="18dp"
            android:background="@drawable/bg_sheet_handle"
            android:backgroundTint="{t['handle']}" />

        <TextView
            android:id="@+id/tvPaywallTitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Clawse Premium"
            android:textColor="{t['ink']}"
            android:textSize="{t['title_size']}"{t['title_bold']}
            android:fontFamily="{t['title_font']}" />

        <TextView
            android:id="@+id/tvPaywallSubtitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:text="Ginger and Casper are free forever. Premium adds more cats and alerts for a guardian."
            android:textColor="{t['soft']}"
            android:textSize="14sp"
            android:lineSpacingExtra="2dp"
            android:fontFamily="@font/bricolage_grotesque" />
{c1}{c2}
        <TextView
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:gravity="center"
            android:text="Pay by card or UPI through Google Play. Subscriptions renew until you cancel them in the Play Store."
            android:textColor="{t['soft']}"
            android:textSize="12sp"
            android:lineSpacingExtra="2dp"
            android:fontFamily="@font/bricolage_grotesque" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:orientation="horizontal">{link(t, "btnRestorePurchases", "Restore purchases")}{link(t, "btnRedeemPromo", "Redeem promo key")}
        </LinearLayout>
    </LinearLayout>
</androidx.core.widget.NestedScrollView>
'''
    (RES / "layout" / name).write_text(xml, encoding="utf-8")
    print("wrote", name)
