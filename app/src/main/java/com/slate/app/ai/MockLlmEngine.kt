package com.slate.app.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Streams a plausible canned answer token-by-token. Used when no on-device model
 * file is present, so the UI, routing and streaming plumbing can be built and
 * demoed without the ~1 GB download.
 */
class MockLlmEngine : BaseLlmEngine() {

    override suspend fun ensureLoaded() {
        _state.value = EngineState.Loading
        delay(400)
        _state.value = EngineState.Ready
    }

    override fun generate(prompt: String, params: GenParams): Flow<String> = flow {
        val reply = cannedFor(prompt)
        for (word in reply.split(" ")) {
            delay(35)
            emit("$word ")
        }
    }

    override fun close() {}

    private fun cannedFor(prompt: String): String {
        val p = prompt.lowercase()
        return when {
            "MEMORY ->" in prompt && "memory" in p ->
                """{"pairs":[
                  {"term":"Numerator","def":"The top number of a fraction"},
                  {"term":"Denominator","def":"The bottom number of a fraction"},
                  {"term":"Proper fraction","def":"Numerator smaller than denominator"},
                  {"term":"Equivalent fractions","def":"Different fractions with the same value"},
                  {"term":"Mixed number","def":"A whole number and a fraction together"},
                  {"term":"Common denominator","def":"The same bottom number for two fractions"}]}"""
            "PUZZLE ->" in prompt && "puzzle" in p ->
                """{"steps":[
                  "Write both fractions with the same denominator",
                  "Find a common denominator for the two fractions",
                  "Convert each fraction to an equivalent fraction",
                  "Add the numerators, keep the denominator",
                  "Simplify the result if possible"]}"""
            "\"questions\":[{\"q\"" in prompt ->
                """{"questions":[
                  {"q":"What is 1/2 + 1/4?","options":["3/4","2/6","1/8","1/2"],"answer":0,"points":10,"explain":"Common denominator 4: 2/4 + 1/4 = 3/4."},
                  {"q":"Add 2/3 + 1/6.","options":["3/9","5/6","1/2","2/9"],"answer":1,"points":15,"explain":"6 is the common denominator: 4/6 + 1/6 = 5/6."},
                  {"q":"Simplify 4/8 + 1/8.","options":["5/8","5/16","1/2","4/8"],"answer":0,"points":20,"explain":"Same denominator: add numerators."},
                  {"q":"A rope is 3/4 m; you cut 1/2 m. What is left?","options":["1/4 m","1/2 m","2/4 m","1 m"],"answer":0,"points":25,"explain":"3/4 - 2/4 = 1/4."},
                  {"q":"Add 5/6 + 7/6.","options":["12/12","2","1","12/6"],"answer":1,"points":30,"explain":"12/6 = 2."}
                ]}"""
            "\"overall\":82" in prompt ->
                """{"overall":82,"verdict":"Good","meters":[
                  {"name":"Pronunciation","score":81,"notes":["Focus on the 'v' sound in 'developer'","Enunciate final consonants in 'purpose'"]},
                  {"name":"Fluency","score":85,"notes":["Pace is fast at ~165 WPM — slow slightly for clarity"]},
                  {"name":"Speech quality","score":84,"notes":["Confident tone; some words blend together"]}],
                  "words":{"analyzed":40,"issues":3,"total":42,"clarity":85},
                  "drill":["purpose","developer","concepts"],
                  "immediate":["Read at 140–150 WPM","Isolate and practise words with the 'v' sound"],
                  "next":["Use a metronome app to keep a steady pace","Read one short paragraph aloud each day"]}"""
            "\"title\":\"week 1:" in prompt.lowercase() || "one-week lesson plan" in p ->
                """{"title":"Week 1: Science — Chemical Reactions and Equations",
                  "objectives":["Students will be able to identify chemical changes in daily life",
                  "Students will be able to write and balance simple chemical equations",
                  "Students will be able to classify reactions (combination, decomposition, displacement)"],
                  "days":[
                  {"day":"Monday","minutes":40,"focus":"Observing changes around us","ncert":"Chapter 1, 1.1 (pp 1-2)"},
                  {"day":"Tuesday","minutes":40,"focus":"Writing chemical equations","ncert":"Chapter 1, 1.1.1 (pp 2-3)"},
                  {"day":"Wednesday","minutes":40,"focus":"Balancing equations: hit-and-trial","ncert":"Chapter 1, 1.1.2 (pp 3-4)"},
                  {"day":"Thursday","minutes":40,"focus":"Types of reactions","ncert":"Chapter 1, 1.2 (pp 5-7)"},
                  {"day":"Friday","minutes":40,"focus":"Recap + local examples (rusting, curd)","ncert":"Chapter 1 review"}]}"""
            "\"confidence\":85" in prompt || "grounded in ncert" in p ->
                """{"answer":"The Pythagoras theorem says that in a right-angled triangle, the square on the hypotenuse equals the sum of the squares on the other two sides: a² + b² = c².\n\nIt is used to find an unknown side, to check if a triangle has a right angle, and in real life for construction, carpentry and navigation.",
                  "confidence":85,
                  "ncert":["Class 9 Mathematics — Chapter 6 (Page 95)","Class 10 Mathematics — Chapter 6 (Page 110)"],
                  "external":["Khan Academy — khanacademy.org"],
                  "analogies":["Like checking if a door frame is square by measuring the diagonal."],
                  "explore":["Can you find a real object in the classroom that forms a right triangle?","How would you prove the theorem with paper squares?"]}"""
            "labelled diagram for the blackboard" in p || "\"nodes\":[{\"id\"" in prompt ->
                """{"title":"The Human Heart",
                  "nodes":[
                  {"id":"body","label":"Body","x":0.5,"y":0.08,"shape":"ellipse"},
                  {"id":"ra","label":"Right atrium","x":0.7,"y":0.32,"shape":"box"},
                  {"id":"rv","label":"Right ventricle","x":0.7,"y":0.62,"shape":"box"},
                  {"id":"lungs","label":"Lungs","x":0.5,"y":0.9,"shape":"ellipse"},
                  {"id":"la","label":"Left atrium","x":0.3,"y":0.32,"shape":"box"},
                  {"id":"lv","label":"Left ventricle","x":0.3,"y":0.62,"shape":"box"}],
                  "edges":[
                  {"from":"body","to":"ra","label":"deoxygenated"},
                  {"from":"ra","to":"rv","label":""},
                  {"from":"rv","to":"lungs","label":"to lungs"},
                  {"from":"lungs","to":"la","label":"oxygenated"},
                  {"from":"la","to":"lv","label":""},
                  {"from":"lv","to":"body","label":"to body"}],
                  "notes":["The left ventricle wall is the thickest — it pumps blood to the whole body",
                  "Blue path = deoxygenated blood, red path = oxygenated blood"]}"""
            "how to use a 3d model" in p ->
                "MODEL: Human Heart (labelled)\n\nPOINT OUT: the four chambers, the thicker left-ventricle wall, " +
                    "and the direction of blood flow (blue = deoxygenated, red = oxygenated).\n\n" +
                    "ASK STUDENTS:\n1. Why is the left ventricle wall thicker than the right?\n" +
                    "2. Trace one drop of blood from the body back to the body — which parts does it pass?\n" +
                    "3. What would happen if a valve did not close properly?\n\n" +
                    "ACTIVITY: In pairs, one student names a chamber, the other points to it on the model and says what it does.  [demo output]"
            "\"misconceptions\":[{\"what\":\"specific wrong idea\"" in prompt || "mark a class" in p ->
                """{"marked":[
                  {"n":1,"answer":"3/4","correct":true,"note":""},
                  {"n":2,"answer":"2/6","correct":false,"note":"added numerators and denominators"},
                  {"n":3,"answer":"3/4","correct":true,"note":""},
                  {"n":4,"answer":"2/5","correct":false,"note":"added numerators and denominators"},
                  {"n":5,"answer":"5/8","correct":false,"note":"used 8 as the common denominator by mistake"}],
                  "correct":2,"total":5,
                  "misconceptions":[
                  {"what":"Adding numerators and denominators straight across","count":2},
                  {"what":"Picking the wrong common denominator","count":1}],
                  "reteach":"Finding a common denominator using a number line."}"""
            "answer:" in p && "quiz" in p ->
                "1. What is 1/2 + 1/4?\n2. Add 2/3 + 1/6.\n3. Simplify 4/8 + 1/8.\n" +
                    "4. A rope is 3/4 m; you cut 1/2 m. What is left?\n5. Add 5/6 + 7/6.\n\n" +
                    "Key: 1) 3/4  2) 5/6  3) 5/8  4) 1/4 m  5) 2.  [demo answer - side-load a model for real output]"
            "misconception" in p ->
                "Misconception: the student is adding numerators and denominators directly " +
                    "(1/2 + 1/3 -> 2/5). Practise: (1) finding a common denominator, " +
                    "(2) equivalent fractions with a number line. [demo answer]"
            else ->
                "Here is a simple explanation. Think of a chapati cut into equal parts: " +
                    "1/2 means one of two equal parts. To add halves and quarters, first make the " +
                    "parts the same size. Check: how many quarters make one half? " +
                    "[demo answer - side-load a Gemma model for real on-device output]"
        }
    }
}
