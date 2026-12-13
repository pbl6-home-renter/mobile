package com.rentify.app.landlord.ui.property

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.landlord.databinding.FragmentCreateBuildingProofBinding
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CreateBuildingProofFragment : BaseFragment<FragmentCreateBuildingProofBinding>(
    FragmentCreateBuildingProofBinding::inflate
) {
    private val viewModel: BuildingViewModel by activityViewModels()

    private val pickProofImagesLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        appendSelectedUris(uris)
    }

    private val pickProofPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        appendSelectedUris(uris)
    }

    override fun initView() {
        val draft = viewModel.createDraft.value

        binding.btnPickProofImages.setOnClickListener {
            pickProofImagesLauncher.launch("image/*")
        }
        binding.btnPickProofPdf.setOnClickListener {
            pickProofPdfLauncher.launch(arrayOf("application/pdf"))
        }
        binding.btnPrevStep.setOnClickListener {
            (activity as? CreateBuildingActivity)?.goToInfoStep()
        }
        binding.btnSubmit.setOnClickListener {
            submitBuildingWithProofs()
        }

        renderProofList(draft.proofs)
    }

    override fun observeData() {
        viewModel.createDraft.collectWhenStarted { draft ->
            renderProofList(draft.proofs)
        }
        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is BuildingActionUiState.Loading -> {
                    binding.btnSubmit.isEnabled = false
                    binding.btnPrevStep.isEnabled = false
                    binding.cardProofError.isVisible = false
                }
                is BuildingActionUiState.Error -> {
                    binding.btnPrevStep.isEnabled = true
                    if (state.code != "GEOCODING_FAILED") {
                        setSubmitButtonEnabled(false)
                        binding.tvProofError.text = state.message
                        binding.cardProofError.isVisible = true
                        viewModel.resetActionState()
                    }
                }
                else -> {
                    binding.btnPrevStep.isEnabled = true
                }
            }
        }
    }

    private fun appendSelectedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingTotalBytes = viewModel.createDraft.value.proofs.sumOf { it.bytes.size.toLong() }
        binding.layoutReadingFiles.isVisible = true
        binding.btnPickProofImages.isEnabled = false
        binding.btnPickProofPdf.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            val (added, skippedCount) = withContext(Dispatchers.IO) {
                val resolver = requireContext().contentResolver
                val result = mutableListOf<BuildingProofDraftFile>()
                var runningTotal = existingTotalBytes
                var skipped = 0

                for (uri in uris) {
                    val remaining = MAX_TOTAL_SIZE_BYTES - runningTotal
                    if (remaining <= 0L) {
                        skipped++
                        continue
                    }

                    var fileName: String? = null
                    var reportedSize = -1L
                    resolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { c ->
                        if (c.moveToFirst()) {
                            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) fileName = c.getString(nameIdx)
                            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !c.isNull(sizeIdx)) reportedSize = c.getLong(sizeIdx)
                        }
                    }

                    if (reportedSize > remaining) {
                        skipped++
                        continue
                    }

                    val bytes = resolver.openInputStream(uri)?.use { stream ->
                        readBytesUpTo(stream, remaining)
                    }
                    if (bytes == null) {
                        skipped++
                        continue
                    }

                    val resolvedName = fileName ?: "proof_${System.currentTimeMillis()}.jpg"
                    val mime = resolver.getType(uri)
                        ?: if (resolvedName.endsWith(".pdf", true)) "application/pdf" else "image/jpeg"
                    result.add(BuildingProofDraftFile(bytes, resolvedName, mime))
                    runningTotal += bytes.size
                }
                result to skipped
            }

            binding.layoutReadingFiles.isVisible = false
            binding.btnPickProofImages.isEnabled = true
            binding.btnPickProofPdf.isEnabled = true

            if (skippedCount > 0) {
                binding.tvProofError.text = "Tổng dung lượng tối đa 10 MB. Đã bỏ qua $skippedCount tệp vượt giới hạn."
                binding.cardProofError.isVisible = true
            } else {
                binding.cardProofError.isVisible = false
            }

            if (added.isNotEmpty()) {
                setSubmitButtonEnabled(true)
                viewModel.updateCreateDraft { it.copy(proofs = it.proofs + added) }
            }
        }
    }

    private fun readBytesUpTo(stream: InputStream, maxBytes: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun renderProofList(proofs: List<BuildingProofDraftFile>) {
        binding.layoutSelectedProofs.removeAllViews()
        val density = resources.displayMetrics.density
        val padPx = (12f * density).toInt()
        val topMarginPx = (8f * density).toInt()
        val thumbSizePx = (48f * density).toInt()
        val thumbMarginPx = (12f * density).toInt()

        proofs.forEachIndexed { index, file ->
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padPx, padPx, padPx, padPx)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = topMarginPx }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * density
                    setColor(Color.parseColor("#F8FAFC"))
                    setStroke((1f * density).toInt(), Color.parseColor("#E2E8F0"))
                }
            }

            val isPdf = file.contentType.equals("application/pdf", ignoreCase = true) ||
                file.fileName.endsWith(".pdf", ignoreCase = true)

            val previewView = if (isPdf) {
                TextView(requireContext()).apply {
                    text = "PDF"
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#DC2626"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 8f * density
                        setColor(Color.parseColor("#FEF2F2"))
                        setStroke((1f * density).toInt(), Color.parseColor("#FECACA"))
                    }
                    layoutParams = LinearLayout.LayoutParams(thumbSizePx, thumbSizePx).apply {
                        marginEnd = thumbMarginPx
                    }
                }
            } else {
                ImageView(requireContext()).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 8f * density
                        setColor(Color.parseColor("#E2E8F0"))
                    }
                    layoutParams = LinearLayout.LayoutParams(thumbSizePx, thumbSizePx).apply {
                        marginEnd = thumbMarginPx
                    }
                    setImageBitmap(decodeThumbnail(file.bytes, thumbSizePx))
                }
            }

            val textCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8f * density).toInt()
                }
            }

            val tvName = TextView(requireContext()).apply {
                text = file.fileName
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                setTextColor(requireContext().getColor(CoreUiR.color.rentify_text_primary))
            }

            val sizeText = formatFileSize(file.bytes.size)
            val tvSize = TextView(requireContext()).apply {
                text = sizeText
                textSize = 11f
                setTextColor(requireContext().getColor(CoreUiR.color.rentify_text_muted))
            }
            textCol.addView(tvName)
            textCol.addView(tvSize)

            val btnPadH = (14f * density).toInt()
            val btnPadV = (10f * density).toInt()
            val btnMinHeight = (36f * density).toInt()
            val btnRemove = MaterialButton(requireContext(), null, android.R.attr.borderlessButtonStyle).apply {
                text = "Xóa"
                textSize = 13f
                isAllCaps = false
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                minimumWidth = 0
                minHeight = btnMinHeight
                minimumHeight = btnMinHeight
                cornerRadius = (10f * density).toInt()
                rippleColor = ColorStateList.valueOf(Color.parseColor("#1ADC2626"))
                setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
                setTextColor(requireContext().getColor(CoreUiR.color.rentify_error))
                setOnClickListener {
                    setSubmitButtonEnabled(true)
                    binding.cardProofError.isVisible = false
                    viewModel.updateCreateDraft { draft ->
                        draft.copy(proofs = draft.proofs.filterIndexed { i, _ -> i != index })
                    }
                }
            }

            card.addView(previewView)
            card.addView(textCol)
            card.addView(btnRemove)
            binding.layoutSelectedProofs.addView(card)
        }
    }

    private fun decodeThumbnail(bytes: ByteArray, targetSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= targetSizePx &&
            bounds.outHeight / (sampleSize * 2) >= targetSizePx
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun formatFileSize(bytes: Int): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            "${(bytes / 1024).coerceAtLeast(1)} KB"
        }
    }

    private fun setSubmitButtonEnabled(enabled: Boolean) {
        binding.btnSubmit.isEnabled = enabled
    }

    private fun submitBuildingWithProofs() {
        val proofs = viewModel.createDraft.value.proofs
        if (proofs.isEmpty()) {
            binding.tvProofError.text = "Chọn tối thiểu 1 ảnh hoặc file PDF minh chứng."
            binding.cardProofError.isVisible = true
            return
        }
        val totalBytes = proofs.sumOf { it.bytes.size.toLong() }
        if (totalBytes > MAX_TOTAL_SIZE_BYTES) {
            binding.tvProofError.text = "Tổng dung lượng tệp vượt quá 10 MB. Vui lòng xóa bớt tệp."
            binding.cardProofError.isVisible = true
            return
        }
        binding.cardProofError.isVisible = false
        viewModel.submitDraftBuilding()
    }

    companion object {
        private const val MAX_TOTAL_SIZE_BYTES = 10L * 1024L * 1024L
    }
}
