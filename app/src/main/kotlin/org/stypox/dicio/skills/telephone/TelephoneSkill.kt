package org.stypox.dicio.skills.telephone

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.sentences.Sentences.Telephone

class TelephoneSkill(
    correspondingSkillInfo: SkillInfo,
    data: StandardRecognizerData<Telephone>,
    val yesNoData: StandardRecognizerData<Sentences.UtilYesNo>,
) : StandardRecognizerSkill<Telephone>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Telephone): SkillOutput {
        val contentResolver = ctx.android.contentResolver
        val userContactName = when (inputData) {
            is Telephone.Dial -> inputData.who?.trim { it <= ' ' } ?: ""
        }
        val contacts = Contact.getFilteredSortedContacts(contentResolver, userContactName)

        // Contacts with no number at all cannot be called, so they must not be allowed to count
        // as the runner-up that turns a clear winner into a "tie" and brings up the chooser.
        val callable = ArrayList<Pair<Contact, List<String>>>()
        for (contact in contacts) {
            val numbers = contact.getNumbers(contentResolver)
            if (numbers.isNotEmpty()) {
                callable.add(Pair(contact, numbers))
            }
            if (callable.size >= 5) {
                break
            }
        }

        if (callable.isEmpty()) {
            return TelephoneOutput(listOf(), yesNoData)
        }

        val ranked = callable.map { ContactMatching.Candidate(it.first, it.first.score) }
        if (ContactMatching.isClearWinner(ranked)) {
            // One person is clearly the one meant. Call them, on their mobile if they have one.
            // Having a second number saved is not a reason to make the user choose a person.
            val (contact, numbers) = callable.first()
            return ConfirmCallOutput(contact.name, numbers[0], yesNoData)
        }

        val validContacts = ArrayList<Pair<String, List<String>>>()
        for ((contact, numbers) in callable) {
            validContacts.add(Pair(contact.name, numbers))
        }

        if (validContacts.size == 1) {
            // Only one person could be meant at all, so do not ask which person.
            val contact = validContacts[0]
            return ConfirmCallOutput(contact.first, contact.second[0], yesNoData)
        }

        // this point will not be reached if a very close match was found
        return TelephoneOutput(validContacts, yesNoData)
    }

    companion object {
        fun call(context: Context, number: String?) {
            val callIntent = Intent(Intent.ACTION_CALL)
            callIntent.data = Uri.parse("tel:$number")
            callIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(callIntent)
        }
    }
}
