package io.github.muserooms.service

import io.github.muserooms.R
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** The commands Muse chooses and makes chats with (`chat.*`). */
internal class ChatCommands(
    private val state: StateFlow<MuseRoomsUiState>,
    private val chat: ChatController,
    private val texts: AppTexts,
) {
    fun commands(session: LinkSession, owner: String): List<Command> {
        val firstMsg = texts.get(R.string.chat_first_message, ChatTargets.FIRST_MESSAGE)
        val name = Parameter(JsonType.STRING, "Exact local chat name, up to 32 characters.")
        fun status(chats: ChatTargets): JSONObject {
            val state = state.value
            return JSONObject().put("next", chats.selected)
                .put("active", if (state.callPhase == CallPhase.IDLE) JSONObject.NULL else state.activeChatName)
        }
        return listOf(
            Command(
                "chat.current",
                "Get the active and next voice and video call destinations on MuseRooms, including side chats.",
            ) {
                status(chat.chatsFor(owner, session))
            },
            Command(
                "chat.list",
                "List main and side chats available for voice and video calls on this MuseRooms. Check before creating or switching.",
            ) {
                val chats = chat.chatsFor(owner, session)
                status(chats).put("names", JSONArray(listOf(ChatTargets.MAIN) + chats.threads.keys))
            },
            Command(
                "chat.switch",
                "Select a listed side chat or Main for future voice and video calls on MuseRooms. The current call stays in place.",
                required = mapOf("name" to name),
            ) {
                status(chat.changeChat(owner, it.getString("name"), ChatAction.SELECT, session))
            },
            Command(
                "chat.create",
                "Create a side chat for voice and video calls on MuseRooms. " +
                    "Set select=true to use it from the next call. " +
                    "Ask permission before sending \"$firstMsg\" to a new chat. Never retry automatically.",
                required = mapOf(
                    "name" to name,
                    "select" to Parameter(JsonType.BOOLEAN, "Use for future calls if true."),
                    "confirmed" to Parameter(JsonType.BOOLEAN, "User confirmed sending the initial message."),
                ),
            ) {
                if (!it.getBoolean("confirmed")) throw CommandFailure("confirmation_required", texts.get(R.string.chat_error_confirmation_required, "Confirmation is required before creating a chat."))
                val action = if (it.getBoolean("select")) ChatAction.CREATE_AND_SELECT else ChatAction.CREATE
                status(chat.changeChat(owner, it.getString("name"), action, session))
            },
        )
    }
}
