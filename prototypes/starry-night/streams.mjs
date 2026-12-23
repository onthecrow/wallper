// The sky's streams: where one ends and the next begins. Which way each flows is in `drift.mjs` (`WAYS`), after the author's drawings over the
// scan. The borders are read off the painting: these points only say about where, `prepare.mjs` draws a smooth curve through them and moves it to lie along the strokes.
// Places are the drawing's pixels; the scan lay in it from (18, 20) to (1890, 1502). Stars and the moon turn clockwise and aren't here.
export const DRAWING = { x: 18, y: 20, w: 1872, h: 1482 };

// Borders, each listed one way. They meet at their ends.
export const BORDERS = {
  top: [[-60, 80], [18, 190], [100, 310], [180, 375], [270, 408], [360, 408], [400, 395], [450, 392], [520, 352], [600, 305], [680, 250], [740, 218], [800, 210], [960, 240], [1100, 270], [1190, 310], [1218, 350], [1230, 400], [1232, 480], [1222, 530], [1190, 580]], // the great wave's upper side and the big swirl's right one
  under: [[1190, 580], [1150, 608], [1080, 626], [1010, 618], [965, 585], [937, 548]], // the big swirl over the lobe
  second: [[-60, 535], [18, 575], [110, 622], [200, 643], [300, 633], [430, 592], [480, 568], [575, 497], [640, 452], [700, 408], [780, 377], [870, 378], [950, 415], [997, 475], [990, 525], [937, 548]],
  lobeLeft: [[850, 800], [800, 755], [755, 690], [722, 630], [715, 596], [717, 557], [730, 517], [750, 486], [779, 460], [814, 445], [854, 440]], // up to the parting its strokes fall from
  lobeTop: [[854, 440], [884, 456], [906, 482], [924, 508], [937, 548]],
  lobeBottom: [[850, 800], [920, 817], [1000, 812], [1060, 785], [1120, 740], [1170, 695], [1230, 660], [1300, 657], [1343, 690], [1350, 735], [1325, 775], [1285, 780], [1258, 750], [1268, 705]],
  hook: [[1290, 830], [1232, 796], [1212, 760], [1225, 722], [1268, 705]], // where the small swirl's outer stream begins
  smallLow: [[1290, 830], [1350, 842], [1420, 822], [1480, 750]], // the small swirl over the light
  smallRight: [[1480, 750], [1492, 695], [1475, 640]],
  smallTop: [[1475, 640], [1435, 580], [1370, 547], [1300, 540], [1240, 555], [1190, 580]],
  low: [[-60, 930], [18, 895], [60, 882], [110, 876], [150, 885], [200, 920], [240, 955], [290, 972], [440, 985], [600, 968], [700, 930], [800, 900], [900, 882], [1030, 876], [1180, 840], [1290, 830]],
  right: [[1480, 750], [1550, 690], [1700, 620], [1890, 550], [2000, 510]],
};
// Borders that go on one into another without a corner; a minus: the other way round.
export const SMOOTH = [['top', 'under'], ['second'], ['-lobeBottom', 'lobeLeft', 'lobeTop'], ['low', 'smallLow', 'right'], ['smallRight', 'smallTop'], ['hook']];

// Which stream lies over which, from the lowest: the upper stream's strip by the big swirl that comes out from under it, the swirls' lobe and what rises out of it apart.
export const ORDER = ['aside', 'upper', 'band', 'lobe', 'rise', 'lower', 'light'];

// Each stream's place, borders one after another; the first one is everywhere else.
export const STREAMS = [
  { name: 'upper', area: null }, // the dark sky and all round the moon
  { name: 'light', area: ['low', 'smallLow', 'right', [2100, 480], [2100, 1800], [-60, 1800]] }, // over the hills
  { name: 'lower', area: ['second', '-lobeTop', '-lobeLeft', 'lobeBottom', '-hook', '-low'] }, // under the swirls
  { name: 'band', area: ['top', 'under', '-second'] }, // the great wave, down into the big swirl
  { name: 'lobe', area: ['lobeLeft', 'lobeTop', '-under', '-smallTop', '-smallRight', '-smallLow', 'hook', '-lobeBottom'] }, // under the big swirl and into the small one
];
