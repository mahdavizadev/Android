from pathlib import Path
root=Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
def edit(rel,fn):
 p=root/rel;s=p.read_text();n=fn(s)
 if n==s:raise SystemExit("No edit: "+rel)
 p.write_text(n)
def dao(s):
 a='    @Query("SELECT * FROM books WHERE id = :id")\n    suspend fun findById(id: Long): BookEntity?\n'
 if 'suspend fun renameBook(' in s:return s
 if a not in s:raise SystemExit("DAO anchor missing")
 return s.replace(a,a+'\n    /** Rename display name only; preserve ID, folder, questions and progress. */\n    @Query("UPDATE books SET name = :newName WHERE id = :id")\n    suspend fun renameBook(id: Long, newName: String): Int\n',1)
def vm(s):
 a='    fun importFolder(treeUri: Uri) = app.importManager.start(treeUri)\n'
 if 'suspend fun renameBook(' in s:return s
 if a not in s:raise SystemExit("VM anchor missing")
 return s.replace(a,'''    suspend fun renameBook(bookId: Long, newName: String): Result<Unit> = runCatching {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Book name cannot be empty." }
        val current = app.database.bookDao().findById(bookId) ?: error("Book not found.")
        val duplicate = app.database.bookDao().findByName(cleanName)
        require(duplicate == null || duplicate.id == bookId) { "A book with this name already exists." }
        app.database.bookDao().renameBook(bookId, cleanName)
    }

'''+a,1)
def screen(s):
 s=s.replace('import androidx.compose.material3.ExperimentalMaterial3Api\n','import androidx.compose.material3.ExperimentalMaterial3Api\nimport androidx.compose.foundation.layout.Box\nimport androidx.compose.material3.DropdownMenu\nimport androidx.compose.material3.DropdownMenuItem\n')
 s=s.replace('import androidx.compose.runtime.remember\n','import androidx.compose.runtime.remember\nimport androidx.compose.runtime.rememberCoroutineScope\n')
 s=s.replace('import androidx.lifecycle.compose.collectAsStateWithLifecycle\n','import androidx.lifecycle.compose.collectAsStateWithLifecycle\nimport kotlinx.coroutines.launch\n')
 s=s.replace('    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }\n','''    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }
    var sortOrder by rememberSaveable { mutableStateOf("name_asc") }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameBook by remember { mutableStateOf<LibraryBook?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
    var renameSaving by remember { mutableStateOf(false) }
''')
 s=s.replace('    val clipboard = LocalClipboardManager.current\n','    val clipboard = LocalClipboardManager.current\n    val scope = rememberCoroutineScope()\n')
 old='''            if (list != null && list.isEmpty()) {
                item(key = "empty") { EmptyLibrary() }
            }
            items(list.orEmpty(), key = { it.id }) { book ->
                BookCard(book, onClick = { onOpenBook(book.id) })
            }
'''
 new='''            if (list != null && list.isEmpty()) item(key = "empty") { EmptyLibrary() }
            if (!list.isNullOrEmpty()) {
                item(key = "sort-controls") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.xs),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(list.size.toString()+" books",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Box {
                            TextButton(onClick={showSortMenu=true}) { Text("Sort: "+when(sortOrder) {
                                "name_desc"->"Name Z–A";"questions"->"Most questions";"progress_desc"->"Most progress";"progress_asc"->"Least progress";else->"Name A–Z"
                            }) }
                            DropdownMenu(expanded=showSortMenu,onDismissRequest={showSortMenu=false}) {
                                listOf("name_asc" to "Name A–Z","name_desc" to "Name Z–A","questions" to "Most questions","progress_desc" to "Most progress","progress_asc" to "Least progress").forEach { (key,label)->
                                    DropdownMenuItem(text={Text(label)},onClick={sortOrder=key;showSortMenu=false})
                                }
                            }
                        }
                    }
                }
            }
            val sortedBooks=remember(list,sortOrder) {
                val source=list.orEmpty()
                when(sortOrder) {
                    "name_desc"->source.sortedByDescending{it.name.lowercase()}
                    "questions"->source.sortedWith(compareByDescending<LibraryBook>{it.total}.thenBy{it.name.lowercase()})
                    "progress_desc"->source.sortedWith(compareByDescending<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    "progress_asc"->source.sortedWith(compareBy<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    else->source.sortedBy{it.name.lowercase()}
                }
            }
            items(sortedBooks,key={it.id}) { book ->
                BookCard(book,onClick={onOpenBook(book.id)},onRename={renameBook=book;renameText=book.name;renameError=null})
            }
'''
 if old not in s:raise SystemExit("List anchor missing")
 s=s.replace(old,new,1)
 if 'renameBook?.let { selected ->' not in s:
  a='    if (addSheet) {\n'
  d='''    renameBook?.let { selected ->
        AlertDialog(onDismissRequest={if(!renameSaving)renameBook=null},title={Text("Rename book")},
            text={Column(verticalArrangement=Arrangement.spacedBy(Dimens.xs)) {
                OutlinedTextField(value=renameText,onValueChange={renameText=it;renameError=null},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Book name")},isError=renameError!=null)
                if(renameError!=null)Text(renameError.orEmpty(),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text("Your questions, stars and study progress will be preserved.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }},
            confirmButton={TextButton(enabled=renameText.isNotBlank()&&!renameSaving,onClick={
                renameSaving=true
                scope.launch { val result=viewModel.renameBook(selected.id,renameText);renameSaving=false
                    result.fold({renameBook=null},{renameError=it.message?:"Could not rename this book."})
                }
            }){Text("Save")}},
            dismissButton={TextButton(enabled=!renameSaving,onClick={renameBook=null}){Text("Cancel")}})
    }

'''+a
  if a not in s:raise SystemExit("Add anchor missing")
  s=s.replace(a,d,1)
 s=s.replace('private fun BookCard(book: LibraryBook, onClick: () -> Unit) {','private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit) {')
 a='''                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = total.toString(),
'''
 b='''                var menuExpanded by remember { mutableStateOf(false) }
                androidx.compose.material3.Box {
                    IconButton(onClick={menuExpanded=true}) { Text("⋮",style=MaterialTheme.typography.titleLarge) }
                    DropdownMenu(expanded=menuExpanded,onDismissRequest={menuExpanded=false}) {
                        DropdownMenuItem(text={Text("Rename")},onClick={menuExpanded=false;onRename()})
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = total.toString(),
'''
 if 'DropdownMenuItem(text={Text("Rename")}' not in s:
  if a not in s:raise SystemExit("Card anchor missing")
  s=s.replace(a,b,1)
 return s
edit("data/db/Daos.kt",dao)
edit("ui/library/LibraryViewModel.kt",vm)
edit("ui/library/LibraryScreen.kt",screen)
print("Added non-destructive book rename and sorting.")
