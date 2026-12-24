package com.example.buzzai

import android.widget.EditText
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.buzzai.databinding.FieldsTextBinding

/** Yazı düzeni, başlık ve fiyat alanları; üretim ve yazı düzenleme ekranları ortak kullanır. */
class TextFields(private val binding: FieldsTextBinding, private val onEdit: ((DesignSpec) -> DesignSpec) -> Unit) {

    private val templates = mapOf(
        binding.chipCampaign to DesignTemplate.CAMPAIGN,
        binding.chipPrice to DesignTemplate.PRICE,
        binding.chipNewProduct to DesignTemplate.NEW_PRODUCT,
        binding.chipSignature to DesignTemplate.SIGNATURE
    )
    private val fields = listOf<Triple<EditText, (DesignSpec) -> String, (DesignSpec, String) -> DesignSpec>>(
        Triple(binding.etTitle, { it.title }, { spec, text -> spec.copy(title = text) }),
        Triple(binding.etSubtitle, { it.subtitle }, { spec, text -> spec.copy(subtitle = text) }),
        Triple(binding.etDiscount, { it.discount }, { spec, text -> spec.copy(discount = text) }),
        Triple(binding.etPrice, { it.price }, { spec, text -> spec.copy(price = text) }),
        Triple(binding.etOldPrice, { it.oldPrice }, { spec, text -> spec.copy(oldPrice = text) })
    )

    init {
        templates.forEach { (chip, template) -> chip.setOnClickListener { onEdit { it.copy(template = template) } } }
    }

    /** Alanları doldurur ve dinlemeye başlar; bir kez çağrılır. */
    fun fill(spec: DesignSpec) {
        for ((field, read, write) in fields) {
            field.setText(read(spec))
            field.doAfterTextChanged { text -> onEdit { write(it, text.toString()) } }
        }
        show(spec)
    }

    /** Seçilen düzene ait alanları gösterir. */
    fun show(spec: DesignSpec) {
        binding.chipGroupTemplate.check(templates.entries.first { it.value == spec.template }.key.id)
        binding.layoutText.isVisible = spec.template.hasText
        binding.etDiscount.isVisible = spec.template.hasBadge
        binding.layoutPrice.isVisible = spec.template.hasPrice
    }

    /** Boş kalmış zorunlu alana götürür; hepsi doluysa null, değilse kullanıcıya söylenecek söz. */
    fun askForMissing(spec: DesignSpec): String? {
        val (field, message) = when {
            spec.template.hasText && spec.title.isBlank() -> binding.etTitle to "Başlığı yaz veya \"Sadece logo\"yu seç."
            spec.template.hasPrice && spec.price.isBlank() -> binding.etPrice to "Fiyatı yaz."
            else -> return null
        }
        field.requestFocus()
        return message
    }
}
