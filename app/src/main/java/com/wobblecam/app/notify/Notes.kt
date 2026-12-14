package com.wobblecam.app.notify

import com.wobblecam.app.Category
import java.time.LocalDate
import kotlin.random.Random

/** One notification. [move] and [at] (seconds) pick the 3D pose, [shout] is the speech bubble in the picture. */
class Note(val id: String, val move: String, val at: Float, val shout: String, val title: String, val text: String)

/** One per character, each with its own words and pose. */
val NOTES = listOf(
    Note("bananacat", "Slip", .5f, "Whoops!", "Banana Cat slipped again 🍌", "Film my next fall on your kitchen floor."),
    Note("babbar", "Aura", 1f, "Respect.", "Don Babbar has entered the chat 🦁", "Stand next to me and look important."),
    Note("bibbo", "Headbang", .5f, "Louder!", "Bibbo found your playlist 🎧", "One eye, no rhythm. Pick a song!"),
    Note("volt", "Drift", .7f, "Vroom!", "Your parking spot is ready 🏎️", "Volt GT fits in your room. Film a drift!"),
    Note("snowy", "Wiggle", .6f, "Meow-ve!", "Snowy wants the good side 🐱", "It's the left one. Come and film me."),
    Note("hana", "Dance", .8f, "With me!", "Hana learned a new dance ✨", "Copy me, then blame the camera."),
    Note("party", "Party", 1f, "Party time!", "Five friends, one tree 🎄", "Christmas Party is here. Start the conga!"),
    Note("santa", "Dance", .6f, "Ho ho go!", "Santa Nick is warming up 🎅", "Deliveries start soon. Dance practice is now."),
    Note("kaju", "Flex", .7f, "So strong!", "Kaju did one push-up 💪", "Nobody saw it. Film the second one?"),
    Note("kai", "Aura", .9f, "Power up!", "Kai is charging up ⚡", "Hair: ready. Scarf: ready. You: ready?"),
    Note("piney", "Shuffle", .6f, "I'm lit!", "This tree can shuffle 🌲", "Piney hit the dance floor. Catch it on video."),
    Note("ginger", "Wiggle", .5f, "Catch me!", "Ginger escaped the cookie jar 🍪", "Put me on the table before someone gets hungry."),
    Note("shibu", "Charge", .5f, "For snacks!", "Sir Woof reports for duty 🛡️", "Your hallway needs a knight. Biscuits welcome."),
    Note("capo", "Sway", .8f, "Easy now.", "Capo says: slow down 🍊", "Breathe in, balance an orange, breathe out."),
    Note("sharky", "Swim", .6f, "Splash!", "There's a shark in the hallway 🦈", "It's only Sharky, and he wants to wiggle."),
    Note("fuzzle", "Clap", .4f, "Bravo!", "Fuzzle is your biggest fan 👏", "Do anything at all and I'll clap."),
    Note("titan", "Robot", .8f, "Beep. Go.", "Titan 7 is online 🤖", "Mission: one robot dance, one human."),
    Note("nacho", "Shuffle", .5f, "Say cheese!", "Nacho brought the cheese 🧀", "You bring the camera. That's the plan."),
    Note("pengu", "Waddle", .6f, "Wait for me!", "Pengu is waddling your way 🐧", "Headphones on. Give me a beat and some floor."),
    Note("rexy", "Roar", .7f, "RAWR!", "Rexy has very short arms 🦖", "He can't hold the phone. Film his roar?"),
    Note("bubba", "Pound", .4f, "Boom boom!", "Bubba is drumming again 🥁", "The drum is his chest. The stage is your room."),
    Note("zorp", "Moonwalk", .7f, "Greetings!", "Zorp landed on your carpet 🛸", "He learned one Earth thing: the moonwalk."),
    Note("rattles", "Headbang", .5f, "No body!", "Rattles feels it in his bones 💀", "All of them. Play some music and stand back."),
    Note("foxy", "Aura", .8f, "Too smooth.", "What does Foxy say? 🦊", "He says the light is great. Film something!"),
    Note("boo", "Boo!", .5f, "Boo!", "Boo is behind you 👻", "Just kidding. Want to scare a friend?"),
    Note("mia", "Boo!", .6f, "Found you…", "Midnight Mia can't sleep 🌙", "Put her in the corridor, then call a friend."),
    Note("jolly", "Clap", .5f, "Ta-da!", "Jolly has a joke ready 🤡", "It isn't funny, but the wiggle after it is."),
    Note("crocky", "Shuffle", .6f, "Snap snap!", "See you later? 🐊", "Crocky would rather see you now."),
    Note("naga", "Snake dance", .8f, "Ssssway!", "Naga hears music 🐍", "Play any song and watch who comes to dance."),
    Note("ember", "Fly", .6f, "Up, up!", "Ember can finally fly 🐉", "Only a little, and mostly sideways."),
    Note("croak", "Leap", .4f, "Ribbit!", "A frog prince in your room 👑", "No kiss needed, just a good leap on video."),
    Note("bubbles", "Swim", .6f, "Blub!", "Bubbles grew legs 🐠", "He has questions. You have a camera."),
    Note("grumble", "Stomp", .5f, "Hmph!", "Grumble is in a mood 😤", "Dancing helps. He'd never say so."),
    Note("pippa", "Hop", .4f, "Boing!", "Pippa hid a carrot 🥕", "It's in your room. Film the search!"),
    Note("mochi", "Backflip", .4f, "Watch this!", "Mochi landed the backflip 🐾", "First try! Well, first try on camera."),
    Note("bao", "Roll", .4f, "Wheee!", "Bao is rolling away 🐼", "Film him before he reaches the kitchen."),
    Note("jingle", "Backflip", .5f, "Jingle jump!", "Jingle passed flight school 🦌", "Backflips were the final exam. Want to see?"),
    Note("twinkle", "Twirl", .3f, "Sparkle on!", "Twinkle saved you a twirl 🦄", "One spin and your room looks better already."),
    Note("rocco", "Shuffle", .7f, "Shhh…", "Rocco borrowed the snacks 🦝", "He left dance moves as payment."),
    Note("breadley", "Sway", .7f, "Freshly baked!", "Breadley is warm and ready 🍞", "Cat in the middle, bread all round."),
    Note("quackson", "Flex", .8f, "Quack. Gym.", "Quackson never skips leg day 🦆", "They're tiny legs, though. Flex with him!"),
    Note("polpo", "Wiggle", .6f, "I'm melting!", "Polpo Gelatino is melting 🍦", "Eight legs, one scoop, not much time."),
    Note("gufo", "Headbang", .6f, "Hoo-ray!", "Half owl, half pineapple 🍍", "Gufo won't explain. He'll only headbang."),
    Note("slippy", "Dance", .7f, "Peel good!", "Slippy says mind your step 🍌", "Put him by the door and see who notices."),
    Note("dumpling", "Wiggle", .6f, "Big wiggle!", "Dumpling takes up space 🦛", "So should you. Film your silliest dance!"),
)

/** Deals the notes like a pack of cards, so nobody comes back until everyone has had a turn. */
object Deck {
    /** Christmas characters only write in December and the first days of January. */
    fun allowed(categories: Set<Category>, day: LocalDate) = Category.FESTIVE !in categories || Category.PALS in categories || day.monthValue == 12 || day.monthValue == 1 && day.dayOfMonth <= 6

    /** [left] is what remains of the pack, [last] who wrote most recently. Returns who is next and the pack after that. */
    fun deal(everyone: List<String>, left: List<String>, last: String?, random: Random = Random): Pair<String, List<String>>? {
        if (everyone.isEmpty()) return null
        val pack = left.filter { it in everyone }.ifEmpty { everyone.shuffled(random).let { if (it.size > 1 && it.first() == last) it.drop(1) + it.first() else it } }
        return pack.first() to pack.drop(1)
    }
}
