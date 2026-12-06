package com.fabricadasextensoes.socialscheduler

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.fabricadasextensoes.socialscheduler.databinding.ActivityAddPostBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AddPostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddPostBinding
    private lateinit var db: DatabaseHelper

    private var selectedMediaUri: String = ""
    private var selectedMediaMime: String = "*/*"
    private val calendar: Calendar = Calendar.getInstance().apply {
        add(Calendar.MINUTE, 2)
    }
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy 'as' HH:mm", Locale("pt", "BR"))

    private val pickMediaLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                selectedMediaUri = uri.toString()
                selectedMediaMime = contentResolver.getType(uri) ?: "*/*"
                binding.tvSelectedMedia.text = "Midia selecionada ($selectedMediaMime)"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddPostBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = DatabaseHelper(this)
        updateDateLabel()

        binding.btnPickMedia.setOnClickListener {
            pickMediaLauncher.launch(arrayOf("image/*", "video/*"))
        }

        binding.btnTagViral.setOnClickListener {
            val current = binding.etCaption.text.toString()
            binding.etCaption.setText("$current #viral #reels #fyp #brasil #tendencia".trim())
        }

        binding.btnTagVendas.setOnClickListener {
            val current = binding.etCaption.text.toString()
            binding.etCaption.setText("$current #promo #novidade #dica #oferta #instagram".trim())
        }

        binding.btnPickDateTime.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    calendar.set(Calendar.YEAR, year)
                    calendar.set(Calendar.MONTH, month)
                    calendar.set(Calendar.DAY_OF_MONTH, day)
                    TimePickerDialog(
                        this,
                        { _, hour, minute ->
                            calendar.set(Calendar.HOUR_OF_DAY, hour)
                            calendar.set(Calendar.MINUTE, minute)
                            calendar.set(Calendar.SECOND, 0)
                            updateDateLabel()
                        },
                        calendar.get(Calendar.HOUR_OF_DAY),
                        calendar.get(Calendar.MINUTE),
                        true
                    ).show()
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        binding.btnSavePost.setOnClickListener {
            saveAndSchedule()
        }
    }

    private fun updateDateLabel() {
        binding.tvSelectedDateTime.text = "Agendado para: ${dateFormat.format(calendar.time)}"
    }

    private fun saveAndSchedule() {
        val selectedPlatforms = mutableListOf<String>()
        if (binding.cbInstagram.isChecked) selectedPlatforms.add("Instagram")
        if (binding.cbTikTok.isChecked) selectedPlatforms.add("TikTok")
        if (binding.cbFacebook.isChecked) selectedPlatforms.add("Facebook")

        if (selectedPlatforms.isEmpty()) {
            Toast.makeText(this, "Selecione pelo menos uma rede social.", Toast.LENGTH_SHORT).show()
            return
        }

        val caption = binding.etCaption.text.toString().trim()
        if (caption.isEmpty() && selectedMediaUri.isEmpty()) {
            Toast.makeText(this, "Adicione uma legenda ou selecione uma midia.", Toast.LENGTH_SHORT).show()
            return
        }

        for (platform in selectedPlatforms) {
            val post = PostItem(
                platform = platform,
                mediaUri = selectedMediaUri,
                mediaMime = selectedMediaMime,
                caption = caption,
                scheduledTime = calendar.timeInMillis,
                isPosted = false
            )

            val newId = db.insertPost(post)
            AlarmScheduler.schedule(this, newId, post.scheduledTime)
        }

        Toast.makeText(
            this,
            "Post agendado para: ${selectedPlatforms.joinToString(", ")}!",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }
}
