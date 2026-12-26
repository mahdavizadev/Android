package com.mcqbooks.study.ui.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Size
import com.mcqbooks.study.R
import java.io.File

/** A page crop shown at full width, decoded no wider than [decodeWidth] pixels. */
@Composable
fun BookImage(
    file: File?,
    decodeWidth: Int,
    modifier: Modifier = Modifier,
    onLoaded: () -> Unit = {},
) {
    val context = LocalContext.current
    var failed by remember(file) { mutableStateOf(false) }

    if (file == null || !file.isFile || failed) {
        Text(
            text = stringResource(R.string.missing_image),
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp),
        )
        return
    }

    val request = remember(file, decodeWidth) {
        ImageRequest.Builder(context)
            .data(file)
            .size(Size(Dimension(decodeWidth), Dimension.Undefined))
            // A re-imported image has the same path, so the date is part of the key.
            .memoryCacheKey("${file.path}:${file.lastModified()}:$decodeWidth")
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.FillWidth,
        onSuccess = { onLoaded() },
        onError = { failed = true },
        modifier = modifier.fillMaxWidth(),
    )
}
