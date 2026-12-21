package com.antiscroller.kitty.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.antiscroller.kitty.R
import com.antiscroller.kitty.auth.GoogleAuthManager
import com.antiscroller.kitty.billing.BillingManager
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.databinding.DialogPaywallBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Premium bottom sheet, drawn in the active app theme (Sticker Pop light or 8-Bit Arcade dark):
 * 1. All-cats pack ($2.50 one-time): unlocks every premium breed.
 * 2. Guardian alerts ($3.00/mo or $30.00/yr subscription, 3-day free trial).
 * 3. Redeem an offline promo key, which unlocks both.
 */
class PaywallBottomSheetDialog : BottomSheetDialogFragment() {

    private var _binding: DialogPaywallBinding? = null
    private val binding get() = _binding!!

    private var billingManager: BillingManager? = null
    private lateinit var dataManager: ScrollDataManager
    private var selectedParentalPeriod: String = BillingManager.PERIOD_MONTHLY

    private val isLightMode: Boolean
        get() = dataManager.getUiTheme() != ScrollDataManager.UI_THEME_DARK

    var onPurchaseCompletedListener: (() -> Unit)? = null

    companion object {
        const val TAG = "PaywallBottomSheet"
        private const val ARG_TARGET_PRODUCT = "target_product"

        fun newInstance(targetProduct: String? = null): PaywallBottomSheetDialog {
            val dialog = PaywallBottomSheetDialog()
            val args = Bundle()
            if (targetProduct != null) {
                args.putString(ARG_TARGET_PRODUCT, targetProduct)
            }
            dialog.arguments = args
            return dialog
        }
    }

    fun setBillingManager(manager: BillingManager) {
        this.billingManager = manager
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        dataManager = ScrollDataManager.getInstance(requireContext())
        // Both layouts share ids and view types, so one binding class binds either
        val layoutRes = themedLayout(requireContext(), R.layout.dialog_paywall_light, R.layout.dialog_paywall)
        _binding = DialogPaywallBinding.bind(inflater.inflate(layoutRes, container, false))
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        // Let the themed sheet background (rounded corners, outline) show instead of Material's grey sheet
        dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundResource(android.R.color.transparent)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()

        val targetProduct = arguments?.getString(ARG_TARGET_PRODUCT)
        if (targetProduct == BillingManager.PRODUCT_PARENTAL_MONTHLY) {
            binding.tvPaywallTitle.text = "Guardian"
            binding.tvPaywallSubtitle.visibility = View.GONE
            val parent = binding.cardParental.parent as? ViewGroup
            if (parent != null) {
                val cosmeticIndex = parent.indexOfChild(binding.cardCosmetics)
                if (cosmeticIndex >= 0) {
                    parent.removeView(binding.cardParental)
                    parent.addView(binding.cardParental, cosmeticIndex)
                }
            }
        }

        billingManager?.onProductDetailsUpdated = {
            activity?.runOnUiThread { updateButtonStates() }
        }
        billingManager?.ensureProductsLoaded()
        updateButtonStates()

        binding.btnBuyCosmetics.setOnClickListener {
            val mgr = billingManager
            if (mgr == null) {
                Toast.makeText(context, "Billing service unavailable. Please check Play Store.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            mgr.launchCosmeticPurchase(requireActivity())
        }

        binding.btnPlanMonthly.setOnClickListener {
            selectedParentalPeriod = BillingManager.PERIOD_MONTHLY
            updateButtonStates()
        }
        binding.btnPlanAnnual.setOnClickListener {
            selectedParentalPeriod = BillingManager.PERIOD_ANNUAL
            updateButtonStates()
        }

        binding.btnBuyParental.setOnClickListener {
            val mgr = billingManager
            if (mgr == null) {
                Toast.makeText(context, "Billing service unavailable. Please check Play Store.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            mgr.launchParentalSubscriptionPurchase(requireActivity(), selectedParentalPeriod)
        }

        binding.btnRestorePurchases.setOnClickListener {
            val mgr = billingManager
            if (mgr == null) {
                Toast.makeText(context, "Billing service unavailable.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnRestorePurchases.isEnabled = false
            binding.btnRestorePurchases.text = "Checking Google Play..."
            mgr.restorePurchases { success, msg ->
                activity?.runOnUiThread {
                    if (_binding == null) return@runOnUiThread
                    binding.btnRestorePurchases.isEnabled = true
                    binding.btnRestorePurchases.text = "Restore"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (success) {
                        updateButtonStates()
                        onPurchaseCompletedListener?.invoke()
                    }
                }
            }
        }

        binding.btnRedeemPromo.setOnClickListener { showRedeemPromoDialog() }
    }

    private fun showRedeemPromoDialog() {
        val context = requireContext()
        val layoutRes = themedLayout(requireContext(), R.layout.dialog_redeem_promo_light, R.layout.dialog_redeem_promo)
        val view = layoutInflater.inflate(layoutRes, null)
        val deviceId = dataManager.promoDeviceId
        val etKey = view.findViewById<EditText>(R.id.etPromoKey)
        view.findViewById<TextView>(R.id.tvPromoDeviceId).text = deviceId

        val dialog = MaterialAlertDialogBuilder(context).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        view.findViewById<View>(R.id.btnCopyPromoDeviceId).setOnClickListener {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Clawse Device ID", deviceId))
            Toast.makeText(context, "Device ID copied", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<View>(R.id.btnRedeemPromoCancel).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnRedeemPromoConfirm).setOnClickListener {
            if (dataManager.redeemPromoKey(etKey.text.toString())) {
                GoogleAuthManager.syncEntitlementsToAccount(requireContext())
                dialog.dismiss()
                Toast.makeText(context, "Promo key redeemed. All cats and Guardian alerts are unlocked.", Toast.LENGTH_LONG).show()
                updateButtonStates()
                onPurchaseCompletedListener?.invoke()
            } else {
                view.findViewById<TextView>(R.id.tvPromoError).apply {
                    text = "This key doesn't match Device ID $deviceId. Check it was made for this phone and pasted in full."
                    visibility = View.VISIBLE
                }
            }
        }
        dialog.show()
    }

    fun updateButtonStates() {
        if (_binding == null) return

        if (dataManager.isCosmeticPackUnlocked) {
            binding.btnBuyCosmetics.text = "Unlocked ✓"
            binding.btnBuyCosmetics.isEnabled = false
            binding.btnBuyCosmetics.alpha = 0.7f
            binding.tvCosmeticsPriceBadge.text = "Owned"
        } else {
            val price = billingManager?.getCosmeticFormattedPrice()
            binding.btnBuyCosmetics.text = if (price != null) "Unlock all cats · $price" else "Unlock all cats"
            binding.tvCosmeticsPriceBadge.text = "One-time"
            binding.btnBuyCosmetics.isEnabled = true
            binding.btnBuyCosmetics.alpha = 1.0f
        }

        binding.btnPlanMonthly.isSelected = selectedParentalPeriod == BillingManager.PERIOD_MONTHLY
        binding.btnPlanAnnual.isSelected = selectedParentalPeriod == BillingManager.PERIOD_ANNUAL

        if (!ScrollDataManager.GUARDIAN_PAYWALL_ENABLED) {
            binding.btnBuyParental.text = "Free for now ✓"
            binding.btnBuyParental.isEnabled = false
            binding.btnBuyParental.alpha = 0.7f
            binding.tvParentalPriceBadge.text = "Free"
            binding.tvParentalTrialBadge.visibility = View.GONE
            binding.btnPlanMonthly.isEnabled = false
            binding.btnPlanAnnual.isEnabled = false
            binding.btnPlanMonthly.alpha = 0.55f
            binding.btnPlanAnnual.alpha = 0.55f
        } else if (dataManager.isParentalSubscribed) {
            binding.btnBuyParental.text = "Active ✓"
            binding.btnBuyParental.isEnabled = false
            binding.btnBuyParental.alpha = 0.7f
            binding.tvParentalPriceBadge.text = "Active"
            binding.tvParentalTrialBadge.visibility = View.GONE
            binding.btnPlanMonthly.isEnabled = false
            binding.btnPlanAnnual.isEnabled = false
            binding.btnPlanMonthly.alpha = 0.55f
            binding.btnPlanAnnual.alpha = 0.55f
        } else {
            binding.btnPlanMonthly.isEnabled = true
            binding.btnPlanAnnual.isEnabled = true
            binding.btnPlanMonthly.alpha = 1.0f
            binding.btnPlanAnnual.alpha = 1.0f

            val mgr = billingManager
            val price = mgr?.getParentalFormattedPrice(selectedParentalPeriod)
            val hasTrial = mgr?.hasParentalFreeTrial(selectedParentalPeriod) == true
            val periodSuffix = if (selectedParentalPeriod == BillingManager.PERIOD_ANNUAL) "/yr" else "/mo"
            if (price != null) {
                val formatted = if (price.contains("/")) price else "$price$periodSuffix"
                binding.btnBuyParental.text = if (hasTrial) "Try free, then $formatted" else "Subscribe · $formatted"
                binding.tvParentalPriceBadge.text = if (hasTrial) "3 days free" else if (selectedParentalPeriod == BillingManager.PERIOD_ANNUAL) "Yearly" else "Monthly"
            } else {
                binding.btnBuyParental.text = "Subscribe"
                binding.tvParentalPriceBadge.text = if (selectedParentalPeriod == BillingManager.PERIOD_ANNUAL) "Yearly" else "Monthly"
            }
            binding.tvParentalTrialBadge.visibility = View.GONE
            binding.btnBuyParental.isEnabled = true
            binding.btnBuyParental.alpha = 1.0f
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        billingManager?.onProductDetailsUpdated = null
        _binding = null
    }
}
