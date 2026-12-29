package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.DocumentDraft
import com.example.domain.DocumentType
import com.example.domain.UserProfile
import com.example.ui.components.DiabloConfirmDialog
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.DiabloNavy
import com.example.ui.theme.DiabloNavyBorder
import com.example.ui.theme.DiabloNavyElevated
import com.example.ui.theme.DiabloVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.IceMuted
import com.example.ui.theme.IceWhite
import com.example.ui.theme.StatusEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(viewModel: DocumentsViewModel) {
    val context = LocalContext.current
    val selectedType by viewModel.selectedType.collectAsStateWithLifecycle()
    val title by viewModel.title.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val targetContext by viewModel.targetContext.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val lastExport by viewModel.lastExport.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsStateWithLifecycle()

    var showProfileSheet by remember { mutableStateOf(false) }
    var showDraftsSheet by remember { mutableStateOf(false) }
    var confirmDiscardForGenerate by remember { mutableStateOf(false) }
    var pendingDraftLoad by remember { mutableStateOf<DocumentDraft?>(null) }
    var pendingDraftDelete by remember { mutableStateOf<DocumentDraft?>(null) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_documents_banner)
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DiabloVoid)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Cinematic Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .aspectRatio(16f / 7.5f)
        ) {
            AsyncImage(
                model = R.drawable.img_documents_banner,
                contentDescription = "Documents studio banner",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(DiabloVoid.copy(alpha = 0.92f), Color.Transparent)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(16.dp)
                    .fillMaxWidth(0.72f)
            ) {
                Text(
                    text = "DOCUMENT ARCHITECT",
                    style = MaterialTheme.typography.headlineMedium,
                    color = IceWhite
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SOPs, CVs, letters & drafts with strict [PLACEHOLDER] integrity. Zero invented facts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceMuted
                )
            }
        }

        // Quick action row: Personal Details + Saved Drafts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { showProfileSheet = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_profile_details_button"),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricBlue)
                Spacer(Modifier.width(6.dp))
                Text("My Details", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { showDraftsSheet = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_saved_drafts_button"),
                border = BorderStroke(1.dp, DiabloNavyBorder)
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = IceWhite)
                Spacer(Modifier.width(6.dp))
                Text("Drafts (${drafts.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Document Type Selector
        Text(
            text = "DOCUMENT TEMPLATE",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricBlue,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DocumentType.entries) { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { viewModel.selectType(type) },
                    label = { Text(type.shortLabel, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = ElectricBlue,
                        labelColor = IceMuted
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedType == type,
                        selectedBorderColor = ElectricBlue,
                        borderColor = DiabloNavyBorder
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Prompt Input & Generate Button
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = targetContext,
                onValueChange = viewModel::updateTargetContext,
                label = { Text("Target university, job role, or email goal") },
                placeholder = { Text("e.g., MSc Computer Science at TU Munich, Fall 2027", color = IceMuted) },
                minLines = 2,
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricBlue,
                    unfocusedBorderColor = DiabloNavyBorder,
                    focusedContainerColor = DiabloNavy,
                    unfocusedContainerColor = DiabloNavy,
                    focusedTextColor = IceWhite,
                    unfocusedTextColor = IceWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_target_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    if (hasUnsavedChanges) {
                        confirmDiscardForGenerate = true
                    } else {
                        viewModel.generateDocument()
                    }
                },
                enabled = !isGenerating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = DiabloVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("generate_document_button")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = DiabloVoid
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Drafting ${selectedType.shortLabel}...")
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate ${selectedType.displayName}")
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
                    Text(
                        text = statusMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = IceWhite,
                        modifier = Modifier.padding(10.dp)
                    )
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
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = IceWhite,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Editable Preview
            OutlinedTextField(
                value = title,
                onValueChange = viewModel::updateTitle,
                label = { Text("Document Title") },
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
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = content,
                onValueChange = viewModel::updateContent,
                label = { Text("Editable Preview") },
                placeholder = { Text("Generated draft will stream here for editing before PDF/DOCX export.", color = IceMuted) },
                minLines = 10,
                maxLines = 24,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricBlue,
                    unfocusedBorderColor = DiabloNavyBorder,
                    focusedContainerColor = DiabloNavy,
                    unfocusedContainerColor = DiabloNavy,
                    focusedTextColor = IceWhite,
                    unfocusedTextColor = IceWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_preview_editor")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Save / Export PDF / Export DOCX / Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.saveCurrentDraft() },
                    modifier = Modifier.weight(1f).testTag("save_draft_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
                Button(
                    onClick = { viewModel.exportPdf(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed, contentColor = IceWhite),
                    modifier = Modifier.weight(1f).testTag("export_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                Button(
                    onClick = { viewModel.exportDocx(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = DiabloVoid),
                    modifier = Modifier.weight(1f).testTag("export_docx_button")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("DOCX")
                }
            }

            if (lastExport != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.shareLastExport(context) },
                    modifier = Modifier.fillMaxWidth().testTag("share_export_button"),
                    border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share ${lastExport?.fileName.orEmpty()}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    // Encrypted Personal Profile Details Sheet
    if (showProfileSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var fullName by remember(profile) { mutableStateOf(profile.fullName) }
        var email by remember(profile) { mutableStateOf(profile.email) }
        var phone by remember(profile) { mutableStateOf(profile.phone) }
        var location by remember(profile) { mutableStateOf(profile.location) }
        var education by remember(profile) { mutableStateOf(profile.education) }
        var work by remember(profile) { mutableStateOf(profile.workExperience) }
        var skills by remember(profile) { mutableStateOf(profile.skills) }
        var achievements by remember(profile) { mutableStateOf(profile.achievements) }
        var target by remember(profile) { mutableStateOf(profile.targetInstitutionOrRole) }
        var extraNotes by remember(profile) { mutableStateOf(profile.extraNotes) }

        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            sheetState = sheetState,
            containerColor = DiabloNavy
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("VERIFIED DETAILS (AES-256 ENCRYPTED)", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                Text(
                    "Leave any field blank to make DIABLO insert a [PLACEHOLDER] instead of guessing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceMuted
                )
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("City, Country") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(education, { education = it }, label = { Text("Education") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(work, { work = it }, label = { Text("Work Experience") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(skills, { skills = it }, label = { Text("Skills") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(achievements, { achievements = it }, label = { Text("Verified Achievements") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(target, { target = it }, label = { Text("Default Target Role / Institution") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(extraNotes, { extraNotes = it }, label = { Text("Additional Verified Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        viewModel.saveProfile(
                            UserProfile(
                                fullName = fullName, email = email, phone = phone, location = location,
                                education = education, workExperience = work, skills = skills,
                                achievements = achievements, targetInstitutionOrRole = target,
                                extraNotes = extraNotes
                            )
                        )
                        showProfileSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Encrypted Details")
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Saved Drafts Sheet
    if (showDraftsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDraftsSheet = false },
            sheetState = sheetState,
            containerColor = DiabloNavy
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("SAVED ENCRYPTED DRAFTS", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                Spacer(Modifier.height(10.dp))
                if (drafts.isEmpty()) {
                    Text("No saved drafts yet.", color = IceMuted, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(drafts, key = { it.id }) { draft ->
                            Surface(
                                color = DiabloNavyElevated,
                                border = BorderStroke(1.dp, DiabloNavyBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hasUnsavedChanges) {
                                            pendingDraftLoad = draft
                                        } else {
                                            viewModel.loadDraft(draft)
                                            showDraftsSheet = false
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(draft.title, style = MaterialTheme.typography.titleMedium, color = IceWhite, maxLines = 1)
                                        Text(draft.type.displayName, style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                    }
                                    IconButton(onClick = { pendingDraftDelete = draft }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete draft", tint = CrimsonRed)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (confirmDiscardForGenerate) {
        DiabloConfirmDialog(
            title = "Discard Unsaved Edits?",
            message = "Generating a new draft will replace your current unsaved text in the editor.",
            confirmLabel = "Replace & Generate",
            isDestructive = true,
            securityNote = "Save your current draft first if you want to keep it.",
            onConfirm = {
                confirmDiscardForGenerate = false
                viewModel.generateDocument()
            },
            onDismiss = { confirmDiscardForGenerate = false }
        )
    }

    pendingDraftLoad?.let { draft ->
        DiabloConfirmDialog(
            title = "Discard Unsaved Edits?",
            message = "Loading \"${draft.title}\" will replace your current unsaved changes.",
            confirmLabel = "Load Draft",
            isDestructive = true,
            securityNote = "Save your current draft first if you want to keep it.",
            onConfirm = {
                pendingDraftLoad = null
                viewModel.loadDraft(draft)
                showDraftsSheet = false
            },
            onDismiss = { pendingDraftLoad = null }
        )
    }

    pendingDraftDelete?.let { draft ->
        DiabloConfirmDialog(
            title = "Delete Saved Draft?",
            message = "Permanently delete \"${draft.title}\" from your encrypted local storage?",
            confirmLabel = "Delete",
            isDestructive = true,
            securityNote = "This action cannot be undone.",
            onConfirm = {
                pendingDraftDelete = null
                viewModel.deleteDraft(draft.id)
            },
            onDismiss = { pendingDraftDelete = null }
        )
    }
}
