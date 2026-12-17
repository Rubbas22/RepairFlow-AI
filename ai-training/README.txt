REPAIRFLOW AI — CUSTOM MODEL TRAINING
Python 3.12 + TensorFlow 2.19.0

1. Dataset: dataset/repairflow_dataset.csv contains 600 newly written AI-assisted draft examples (20 intents, 30 each), no copied public dataset. It is NOT evidence of sole student authorship. Review, correct and replace/add examples using your own repair-shop knowledge. Add your own rows in dataset/student_examples.csv (text,intent,source; source=student_authored). Aim for 10–50 more distinct examples per intent, and retain honest provenance. If the instructor requires fully student-authored data, replace the draft examples with your own original questions, preserving all 20 labels. Do not submit AI-assisted text as entirely your own. Ask the instructor whether AI-assisted dataset development is acceptable if uncertain.
2. From extracted folder in PowerShell run: py -3.12 model/train_model.py
3. Outputs are created only after actual training: model/repairflow_model.keras, model/repairflow_model.tflite, preprocessing/*.json, reports/*.png, reports/*.json, reports/test_predictions.csv, dataset/train.csv, validation.csv, test.csv.
4. Send evaluation_metrics.json and all four deployment files (TFLite + three JSON files) for Java integration. Do not upload personal customer information. No Firebase changes in this package.
5. The held-out examples come from the same dataset source; generalization should also be checked with genuinely new student-written queries not used during training or threshold tuning. Review test_predictions.csv and report actual metrics, not a target score.

Architecture: random trainable embedding -> global average pooling -> dense ReLU -> dropout -> softmax over 20 labels. No pretrained models or APIs. Text normalization, padding and vocabulary are shared with the future Java inference implementation. An intent classifier is not a generative LLM. Firebase personalization is a separate application layer and is not included here.

The data validation path and Python syntax were checked. TensorFlow training and conversion need to run on your own machine; this package does not contain a fabricated pretrained model or evaluation results.
