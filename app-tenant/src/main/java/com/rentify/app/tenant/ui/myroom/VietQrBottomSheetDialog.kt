package com.rentify.app.tenant.ui.myroom

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.toVnd
import com.rentify.app.core.ui.R as CoreR
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.databinding.BottomSheetVietQrBinding
import kotlinx.coroutines.launch

class VietQrBottomSheetDialog : BottomSheetDialogFragment() {

    private var _binding: BottomSheetVietQrBinding? = null
    private val binding get() = _binding!!

    private val viewModel: VietQrViewModel by viewModels {
        VietQrViewModelFactory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetVietQrBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val invoiceId = arguments?.getString(ARG_INVOICE_ID).orEmpty()
        val invoiceCode = arguments?.getString(ARG_INVOICE_CODE).orEmpty()
        val period = arguments?.getString(ARG_PERIOD).orEmpty()

        binding.tvQrInvoiceCode.text = "Hóa đơn: $invoiceCode"
        binding.tvQrInvoicePeriod.text = "Kỳ: $period"

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { renderState(it) }
            }
        }
        if (savedInstanceState == null) viewModel.loadQr(invoiceId)

        binding.btnCloseQr.setOnSingleClickListener { dismiss() }
        binding.btnDonePayment.setOnSingleClickListener { dismiss() }
    }

    private fun renderState(state: UiState<InvoicePaymentQrResponseDto>) {
        val loading = state is UiState.Loading || state is UiState.Idle
        binding.pbQrLoading.isVisible = loading
        binding.tvQrError.isVisible = state is UiState.Error
        binding.tvQrBankInfo.isVisible = state is UiState.Success

        when (state) {
            is UiState.Success -> {
                val qr = state.data
                binding.tvQrInvoiceAmount.text = qr.amountLong.toVnd()
                binding.tvQrBankInfo.text = "${qr.bankCode} - ${qr.accountNumber}\n${qr.accountName}\nNội dung chuyển khoản: ${qr.code}"
                binding.ivQrCodeImage.load(qr.qrUrl) { crossfade(true) }
                binding.btnOpenQrUrl.isVisible = true
                binding.btnOpenQrUrl.setOnSingleClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qr.qrUrl)))
                }
            }
            is UiState.Error -> {
                binding.tvQrError.text = state.message
                binding.ivQrCodeImage.setImageResource(CoreR.drawable.ic_qr_code)
                binding.btnOpenQrUrl.isVisible = false
            }
            else -> binding.btnOpenQrUrl.isVisible = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_INVOICE_CODE = "arg_invoice_code"
        private const val ARG_PERIOD = "arg_period"
        private const val ARG_INVOICE_ID = "arg_invoice_id"

        fun newInstance(
            invoiceId: String,
            invoiceCode: String,
            period: String
        ): VietQrBottomSheetDialog {
            return VietQrBottomSheetDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_INVOICE_ID, invoiceId)
                    putString(ARG_INVOICE_CODE, invoiceCode)
                    putString(ARG_PERIOD, period)
                }
            }
        }
    }
}
