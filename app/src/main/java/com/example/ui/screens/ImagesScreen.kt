package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CropMode
import com.example.domain.ImageFilter
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.DiabloNavy
import com.example.ui.theme.DiabloNavyBorder
import com.example.ui.theme.DiabloVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.IceMuted
import com.example.ui.theme.IceWhite
import com.example.ui.theme.StatusEmerald

@Composable
fun ImagesScreen(viewModel: ImagesViewModel) {
    val context = LocalContext.current
    val preview by viewModel.previewBitmap.collectAsStateWithLifecycle()
    val edit by viewModel.editState.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val isAiEditing by viewModel.isAiEditing.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()

    var aiPrompt by rememberSaveable { mutableStateOf("") }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadImage(context, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiabloVoid)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("IMAGE STUDIO", style = MaterialTheme.typography.headlineMedium, color = IceWhite)
                Text("Crop, filters, text & Gemini AI editing", style = MaterialTheme.typography.bodySmall, color = IceMuted)
            }
            Button(
                onClick = {
                    pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = DiabloVoid),
                modifier = Modifier.testTag("pick_image_button")
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Canvas Preview Box
        Surface(
            color = DiabloNavy,
            border = BorderStroke(1.dp, DiabloNavyBorder),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                val bmp = preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            tint = ElectricBlue.copy(alpha = 0.7f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Select a photo to edit", color = IceMuted, style = MaterialTheme.typography.bodyMedium)
                        Text("Uses zero-permission Android Photo Picker", color = IceMuted.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (isAiEditing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DiabloVoid.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = ElectricBlue)
                            Spacer(Modifier.height(10.dp))
                            Text("Gemini Nano Banana editing...", color = IceWhite, style = MaterialTheme.typography.labelLarge)
                            Text("Synthesis can take 30–60 seconds", color = IceMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = ElectricBlueContainer,
                border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(statusMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = IceWhite, modifier = Modifier.padding(10.dp))
            }
        }
        if (!errorMsg.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = CrimsonContainer,
                border = BorderStroke(1.dp, CrimsonRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = IceWhite, modifier = Modifier.padding(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Undo / Rotate / Reset / Save row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.undo() },
                enabled = canUndo && !isAiEditing,
                modifier = Modifier.weight(1f).testTag("undo_image_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo", maxLines = 1)
            }
            OutlinedButton(
                onClick = { viewModel.rotate90() },
                enabled = preview != null,
                modifier = Modifier.weight(1f).testTag("rotate_image_button")
            ) {
                Icon(Icons.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Rotate", maxLines = 1)
            }
            OutlinedButton(
                onClick = { viewModel.resetEdits() },
                enabled = preview != null,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { viewModel.saveToGallery(context) },
            enabled = preview != null,
            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed, contentColor = IceWhite),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_gallery_button")
        ) {
            Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save to Gallery")
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Crop modes
        Text("CROP RATIO", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp)) {
            items(CropMode.entries) { mode ->
                FilterChip(
                    selected = edit.cropMode == mode,
                    onClick = { viewModel.setCropMode(mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = ElectricBlue,
                        labelColor = IceMuted
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Filters
        Text("FILTERS", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ImageFilter.entries) { f ->
                FilterChip(
                    selected = edit.filter == f,
                    onClick = { viewModel.setFilter(f) },
                    label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonContainer,
                        selectedLabelColor = IceWhite,
                        labelColor = IceMuted
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Brightness & Contrast sliders
        Text(
            "BRIGHTNESS (${edit.brightness.toInt()})",
            style = MaterialTheme.typography.labelSmall,
            color = IceMuted
        )
        Slider(
            value = edit.brightness,
            onValueChange = viewModel::setBrightness,
            valueRange = -100f..100f,
            colors = SliderDefaults.colors(thumbColor = ElectricBlue, activeTrackColor = ElectricBlue)
        )
        Text(
            "CONTRAST (${"%.2f".format(edit.contrast)}x)",
            style = MaterialTheme.typography.labelSmall,
            color = IceMuted
        )
        Slider(
            value = edit.contrast,
            onValueChange = viewModel::setContrast,
            valueRange = 0.5f..1.8f,
            colors = SliderDefaults.colors(thumbColor = CrimsonRed, activeTrackColor = CrimsonRed)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Text overlay
        OutlinedTextField(
            value = edit.overlayText,
            onValueChange = viewModel::setOverlayText,
            label = { Text("Overlay Text") },
            placeholder = { Text("Add caption on image...", color = IceMuted) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricBlue,
                unfocusedBorderColor = DiabloNavyBorder,
                focusedContainerColor = DiabloNavy,
                unfocusedContainerColor = DiabloNavy,
                focusedTextColor = IceWhite,
                unfocusedTextColor = IceWhite
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { viewModel.toggleTextPosition() }, modifier = Modifier.weight(1f)) {
                Text(if (edit.textAtBottom) "Position: Bottom" else "Position: Top")
            }
            OutlinedButton(onClick = { viewModel.toggleTextColor() }, modifier = Modifier.weight(1f)) {
                Text(if (edit.textIsCyan) "Text: Electric Blue" else "Text: Ice White")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Real Gemini AI Image Edit section
        Surface(
            color = DiabloNavy,
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("AI EDIT (GEMINI NANO BANANA 2.1)", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Describe your edit. Requires Firebase Blaze billing on the linked project for image model calls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceMuted
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiPrompt,
                    onValueChange = { aiPrompt = it },
                    placeholder = { Text("e.g., Turn lighting into dramatic cyberpunk rain", color = IceMuted) },
                    modifier = Modifier.fillMaxWidth().testTag("ai_image_prompt_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.runAiEdit(aiPrompt) },
                    enabled = preview != null && !isAiEditing && aiPrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = DiabloVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_ai_image_edit_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply AI Edit")
                }
            }
        }
    }
}
