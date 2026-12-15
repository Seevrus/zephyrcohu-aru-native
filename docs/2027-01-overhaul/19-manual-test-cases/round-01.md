- Készletlista both shows up in the main screen and in errands. I believe it belongs to the main screen
  - when the round is finished, only the latter one is shown, in errands, though as the test case say, it is about the day
  - instead of remowing the switch, make it disabled (gray out the round option)
- the requirement is actually simpler. From ZB-25: "cikkenként az adott napi induló készlet és fogyás, valamint a kurrens készlet". So "Be" (what was loaded, I think) and "Storno" is not needed. Basically the question: today or in this round, how many was sold and how many is left. Later we can extend it
- question: does the list include only the expirations where the start is nonzero? Similarly how loading was fixed in an earlier task, to avoid scatter about items zeroing
- search is not needed. What would be useful in its place is a simple filter: all or changed only
  - this does not affect the print, that is governed by the global setting. Lets use the existing one (YAGNI to separate it into two, it can be done later if requested)
- item header: name is enough (like in the case when we select items to sell, it is a good identifier). Unit is also not needed
  - with this change, font size can be increased a bit
  - this does not affect the print, that looks mostly good as is
- expiratiion date font size is way larger than everything else, including the item header
- can you design something themed similarly to the review screen? Yes, here we need some columns instead of rows and font size can differ, but the theme, so to say, would be nie to be consistent in the app
- print should be move up above the list. Granted, this will require more scrolling to see the items, but less when print is needed. It is a tradeoff, and I think the suggestion will be more usable by us.

What does the 9th test case mean (user without any store)? A store can have a user. Not required. When starting a round, the user can choose a store (own, or without owner). This list is about the store. What movement the current store did have on the round or on that day.
