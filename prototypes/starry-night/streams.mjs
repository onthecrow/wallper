// The sky's streams. Which way each flows is the author's drawing over the scan (22.12.2026); where one ends and the next begins is
// read off the painting: these points only say about where, `prepare.mjs` draws a smooth curve through them and moves it to lie along the strokes.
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

// Where a stream turns back between two borders. No stroke goes round there: they go out before it and come after it.
export const CORNERS = [{ stream: 'lower', at: [1235, 835], r: 0.036 }, { stream: 'upper', at: [1480, 750], r: 0.055 }, { stream: 'upper', at: [1190, 580], r: 0.055 }];

// Which stream lies over which, from the lowest.
export const ORDER = ['upper', 'band', 'lobe', 'lower', 'light'];

// Each stream's place, borders one after another; the first one is everywhere else. By a border its strokes go along it, the way `edges` says.
export const STREAMS = [
  { name: 'upper', area: null, // the dark sky and all round the moon: to the left
    flow: [
      [[1435, 245], [1340, 240], [1290, 265], [1180, 265], [1060, 245], [960, 215]], [[1470, 290], [1435, 245], [1370, 170], [1310, 110], [1250, 70], [1110, 45], [1040, 65], [960, 115]],
      [[1395, 195], [1375, 120], [1378, 50]], [[990, 25], [895, 80]], [[955, 160], [820, 190], [700, 175], [600, 150], [440, 147]], [[715, 170], [640, 200], [545, 250]],
      [[345, 155], [270, 215], [210, 230], [130, 190], [60, 110]], [[350, 320], [260, 312], [190, 280]],
      [[1855, 475], [1780, 520], [1670, 520], [1600, 480], [1520, 400], [1470, 290], [1475, 190], [1505, 105], [1610, 65]], [[1675, 520], [1530, 532], [1430, 515], [1325, 488]], [[1835, 500], [1770, 560], [1700, 595], [1590, 600], [1520, 632]]],
    edges: ['-top', 'smallRight', 'smallTop', '-right'] },
  { name: 'light', area: ['low', 'smallLow', 'right', [2100, 480], [2100, 1800], [-60, 1800]], // over the hills: to the left
    flow: [[[1990, 655], [1890, 660], [1750, 690], [1650, 760], [1550, 840], [1400, 885], [1180, 905], [900, 940], [630, 1008], [440, 1030], [290, 1028], [180, 1020], [60, 990]]],
    edges: ['-right', '-smallLow', '-low'] },
  { name: 'lower', area: ['second', '-lobeTop', '-lobeLeft', 'lobeBottom', '-hook', '-low'], // to the right: up over the lobe, and under it into the small swirl
    flow: [[[-60, 720], [18, 745], [110, 785], [230, 805], [308, 806], [400, 795], [480, 765], [540, 690], [620, 590], [690, 470], [780, 402], [880, 408], [950, 450], [968, 530]],
      [[480, 765], [550, 850], [660, 915], [800, 860], [940, 832], [1060, 828], [1130, 780], [1190, 700], [1250, 685], [1295, 700], [1310, 740]]],
    edges: ['second', 'lobeLeft', 'lobeTop', 'lobeBottom', 'low', 'hook'] },
  { name: 'band', area: ['top', 'under', '-second'], // the great wave: to the right and down into the big swirl
    flow: [[[-60, 350], [18, 400], [100, 465], [200, 505], [280, 512], [350, 505], [440, 468], [600, 390], [760, 310], [880, 300], [980, 345], [1050, 430], [1090, 570], [1060, 600], [1005, 590], [975, 560]]],
    edges: ['top', 'under', 'second'] },
  { name: 'lobe', area: ['lobeLeft', 'lobeTop', '-under', '-smallTop', '-smallRight', '-smallLow', 'hook', '-lobeBottom'], // out of the small swirl, to the left and up into the lobe
    flow: [[[1240, 740], [1265, 800], [1340, 820], [1390, 810], [1425, 750], [1420, 660], [1370, 615], [1280, 605], [1210, 620], [1100, 680], [1000, 708], [930, 700], [850, 650], [820, 580], [830, 490]]],
    edges: ['smallLow', 'smallRight', 'smallTop', 'under', '-lobeTop', '-lobeBottom', 'lobeLeft', '-hook'] },
];
