# CI only: the same walk over the share sheet as nothingLargerThanItIsShownIsDrawn, printing instead of judging
p = 'next/src/test/kotlin/com/oneuibook/siren/next/ui/SmallMotionSharePopupTest.kt'
s = open(p).read()
a = s.index('    @Test fun nothingLargerThanItIsShownIsDrawn')
b = s.index('    @Test fun thePicturesGoWithTheFinger')
m = s[a:b].replace('nothingLargerThanItIsShownIsDrawn', 'measured')
i = m.index('                // (a neighbour stands'); j = m.index('                val bytes ='); k = m.index('                assertTrue("$size $kind $l: $bytes bytes"')
e = m.index('\n', k)
m = m[:i] + m[j:k] + '                println("MEASURE $size $kind $l: ${mine.size} pictures, $bytes bytes, " + mine.entries.sortedByDescending { it.key.width * it.key.height }.take(4).joinToString { (b, at) -> "${b.width}x${b.height} at ${at.toInt()}" })' + m[e:]
open(p, 'w').write(s[:b] + m + s[b:])
